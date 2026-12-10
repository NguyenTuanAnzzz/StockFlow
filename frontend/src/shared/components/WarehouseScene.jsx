import { useEffect, useRef } from 'react';
import { Canvas, useFrame, useThree } from '@react-three/fiber';
import { BoxGeometry } from 'three';

// Cảnh kho trang trí (aria-hidden). Màu lấy theo DESIGN.md.
// Chuyển động có mục đích, chạy một lần rồi dừng:
//   1. Kho xoay vào khi mở trang.
//   2. Thùng hàng trên pallet được đưa vào ô kệ đang thiếu hàng (đúng việc StockFlow làm).
// Người dùng kéo chuột để xoay kho trọn 360 độ; thả ra thì kho quay chậm dần rồi dừng.
// prefers-reduced-motion: không chạy hiệu ứng tự động, cảnh đứng yên.

const INTRO_DURATION = 1.4; // giây
const INTRO_FROM = -0.7; // radian, khoảng -40 độ
const RESTOCK_DELAY = 1.5;
const RESTOCK_DURATION = 1.8;
const DRAG_SPEED = 0.008; // radian mỗi pixel
const SPIN_FRICTION = 3.5; // quán tính tắt dần sau khi thả

const RACK = '#8794ab';
const SHELF = '#c3ccda';
const BOX = '#ffffff';
const ACCENT = '#1d4ed8';
const FLOOR = '#dbe3f2';

// Vị trí trong hệ toạ độ của cả cảnh
const PALLET = [0.6, 0, 1.4];
const RESTOCK_FROM = [PALLET[0], 1.06, PALLET[2] - 0.3];
const SLOT = [1.4, 1.48, -1.6];
const SLOT_FRONT_Z = -0.55;
const BOX_SIZE = [0.8, 0.6, 0.8];
const SLOT_SIZE = [0.5, 0.55, 0.7];

const prefersReducedMotion = () =>
  typeof window !== 'undefined' && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

const clamp01 = (t) => Math.min(Math.max(t, 0), 1);
const lerp = (a, b, t) => a + (b - a) * t;
const easeOutCubic = (t) => 1 - (1 - t) ** 3;
const easeInOutCubic = (t) => (t < 0.5 ? 4 * t ** 3 : 1 - (-2 * t + 2) ** 3 / 2);

function Box({ position, size = BOX_SIZE, color = BOX }) {
  return (
    <mesh position={position} castShadow receiveShadow>
      <boxGeometry args={size} />
      <meshStandardMaterial color={color} roughness={0.8} />
    </mesh>
  );
}

function Rack({ x, z, fill }) {
  const posts = [
    [-1.1, -0.45],
    [1.1, -0.45],
    [-1.1, 0.45],
    [1.1, 0.45],
  ];
  const levels = [0.05, 1.15, 2.25];

  return (
    <group position={[x, 0, z]}>
      {posts.map(([px, pz]) => (
        <mesh key={`${px}${pz}`} position={[px, 1.4, pz]} castShadow>
          <boxGeometry args={[0.08, 2.8, 0.08]} />
          <meshStandardMaterial color={RACK} metalness={0.3} roughness={0.5} />
        </mesh>
      ))}
      {levels.map((y, level) => (
        <group key={y}>
          <mesh position={[0, y, 0]} castShadow receiveShadow>
            <boxGeometry args={[2.3, 0.06, 1]} />
            <meshStandardMaterial color={SHELF} />
          </mesh>
          {fill[level].map((slot) => (
            <Box key={slot} position={[-0.6 + slot * 0.6, y + 0.33, 0]} size={SLOT_SIZE} />
          ))}
        </group>
      ))}
    </group>
  );
}

const SLOT_OUTLINE = new BoxGeometry(...SLOT_SIZE);

/** Toàn bộ cảnh + hai hiệu ứng một lần + kéo để xoay. */
function Warehouse() {
  const rig = useRef();
  const movingBox = useRef();
  const marker = useRef();
  const { gl, invalidate } = useThree();

  const reduced = useRef(prefersReducedMotion());
  const startedAt = useRef(null);
  const drag = useRef({ active: false, lastX: 0, lastTime: 0, velocity: 0, target: 0, current: 0 });

  // Kéo chuột (hoặc ngón tay) ngang để xoay.
  useEffect(() => {
    const el = gl.domElement;
    el.style.cursor = 'grab';
    el.style.touchAction = 'pan-y';

    const onDown = (e) => {
      const d = drag.current;
      d.active = true;
      d.lastX = e.clientX;
      d.lastTime = e.timeStamp;
      d.velocity = 0;
      el.setPointerCapture(e.pointerId);
      el.style.cursor = 'grabbing';
    };
    const onMove = (e) => {
      const d = drag.current;
      if (!d.active) return;
      const step = (e.clientX - d.lastX) * DRAG_SPEED;
      const dt = Math.max((e.timeStamp - d.lastTime) / 1000, 1 / 120);
      d.target += step;
      d.velocity = step / dt; // radian mỗi giây, dùng cho quán tính khi thả
      d.lastX = e.clientX;
      d.lastTime = e.timeStamp;
      invalidate();
    };
    const onUp = (e) => {
      const d = drag.current;
      if (!d.active) return;
      d.active = false;
      // Dừng tay một lúc rồi mới thả thì không văng tiếp
      if (e.timeStamp - d.lastTime > 80) d.velocity = 0;
      if (el.hasPointerCapture(e.pointerId)) el.releasePointerCapture(e.pointerId);
      el.style.cursor = 'grab';
      invalidate();
    };

    el.addEventListener('pointerdown', onDown);
    el.addEventListener('pointermove', onMove);
    el.addEventListener('pointerup', onUp);
    el.addEventListener('pointercancel', onUp);
    return () => {
      el.removeEventListener('pointerdown', onDown);
      el.removeEventListener('pointermove', onMove);
      el.removeEventListener('pointerup', onUp);
      el.removeEventListener('pointercancel', onUp);
    };
  }, [gl, invalidate]);

  useFrame((state, delta) => {
    if (!rig.current || !movingBox.current) return;
    let animating = false;

    // 1 + 2: hiệu ứng mở trang
    let intro = 1;
    let restock = 0;
    if (!reduced.current) {
      if (startedAt.current === null) startedAt.current = state.clock.elapsedTime;
      const elapsed = state.clock.elapsedTime - startedAt.current;
      intro = clamp01(elapsed / INTRO_DURATION);
      restock = clamp01((elapsed - RESTOCK_DELAY) / RESTOCK_DURATION);
      animating = restock < 1;
    }

    // Kéo: tiến dần về góc đích, mượt theo thời gian khung hình; sau khi thả thì quay tiếp theo quán tính
    const d = drag.current;
    if (!d.active && Math.abs(d.velocity) > 0.01) {
      d.target += d.velocity * delta;
      d.velocity *= Math.exp(-delta * SPIN_FRICTION);
      animating = true;
    }
    d.current += (d.target - d.current) * (1 - Math.exp(-delta * 10));
    if (Math.abs(d.target - d.current) > 0.0005) animating = true;
    else d.current = d.target;

    rig.current.rotation.y = lerp(INTRO_FROM, 0, easeOutCubic(intro)) * (reduced.current ? 0 : 1) + d.current;

    // Thùng hàng: nửa đầu nâng lên và tới trước ô kệ, nửa sau đẩy vào ô.
    const lift = easeInOutCubic(clamp01(restock / 0.55));
    const push = easeInOutCubic(clamp01((restock - 0.55) / 0.45));
    const box = movingBox.current;
    box.position.set(
      lerp(RESTOCK_FROM[0], SLOT[0], lift),
      lerp(RESTOCK_FROM[1], SLOT[1], lift) + Math.sin(Math.PI * lift) * 0.5,
      lerp(lerp(RESTOCK_FROM[2], SLOT_FRONT_Z, lift), SLOT[2], push),
    );
    box.scale.set(
      lerp(1, SLOT_SIZE[0] / BOX_SIZE[0], lift),
      lerp(1, SLOT_SIZE[1] / BOX_SIZE[1], lift),
      lerp(1, SLOT_SIZE[2] / BOX_SIZE[2], lift),
    );
    if (marker.current) marker.current.visible = restock < 1;

    if (animating) state.invalidate();
  });

  return (
    <group ref={rig}>
      <mesh rotation={[-Math.PI / 2, 0, 0]} position={[0, -0.02, 0]} receiveShadow>
        <planeGeometry args={[7, 7]} />
        <meshStandardMaterial color={FLOOR} roughness={1} />
      </mesh>

      <Rack x={-1.4} z={-1.6} fill={[[0, 1, 2], [0, 2], [1]]} />
      <Rack x={1.4} z={-1.6} fill={[[0, 1, 2], [0, 2], [0, 1]]} />

      {/* Ô thiếu hàng: viền xanh, biến mất khi thùng hàng được đưa vào */}
      <lineSegments ref={marker} position={SLOT}>
        <edgesGeometry args={[SLOT_OUTLINE]} />
        <lineBasicMaterial color={ACCENT} />
      </lineSegments>

      {/* Pallet hàng đang nhập kho: điểm nhấn màu duy nhất */}
      <group position={PALLET}>
        <mesh position={[0, 0.08, 0]} castShadow receiveShadow>
          <boxGeometry args={[1.8, 0.16, 1.3]} />
          <meshStandardMaterial color={SHELF} />
        </mesh>
        <Box position={[-0.45, 0.46, -0.3]} color={ACCENT} />
        <Box position={[0.45, 0.46, -0.3]} color={ACCENT} />
        <Box position={[-0.45, 0.46, 0.35]} color={BOX} />
      </group>

      {/* Thùng hàng sẽ được đưa lên kệ */}
      <mesh ref={movingBox} position={RESTOCK_FROM} castShadow>
        <boxGeometry args={BOX_SIZE} />
        <meshStandardMaterial color={ACCENT} roughness={0.8} />
      </mesh>

      <Box position={[-2.2, 0.3, 1.6]} color={BOX} />
    </group>
  );
}

export default function WarehouseScene() {
  return (
    <Canvas
      aria-hidden="true"
      frameloop="demand"
      shadows
      dpr={[1, 2]}
      camera={{ position: [8.5, 7, 9.5], fov: 30, near: 0.1, far: 100 }}
      onCreated={({ camera }) => camera.lookAt(0, 0.9, 0)}
    >
      <hemisphereLight args={['#ffffff', '#c9d3e6', 0.9]} />
      <directionalLight
        position={[5, 9, 6]}
        intensity={1.6}
        castShadow
        shadow-mapSize={[1024, 1024]}
        shadow-camera-left={-5}
        shadow-camera-right={5}
        shadow-camera-top={5}
        shadow-camera-bottom={-5}
        shadow-bias={-0.0005}
      />
      <Warehouse />
    </Canvas>
  );
}
