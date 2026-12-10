import { useRef } from 'react';
import { Canvas, useFrame } from '@react-three/fiber';
import { BoxGeometry } from 'three';

// Cảnh kho trang trí (aria-hidden). Màu lấy theo DESIGN.md.
// Chuyển động: xoay vào một lần khi mở trang rồi đứng yên (MOTION 1).

const INTRO_DURATION = 0.9; // giây
const INTRO_FROM = -0.35; // radian, khoảng -20 độ
const INTRO_TO = 0;

const prefersReducedMotion = () =>
  typeof window !== 'undefined' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches;

const easeOutCubic = (t) => 1 - (1 - t) ** 3;

// Bọc cả cảnh, quay từ INTRO_FROM về INTRO_TO rồi dừng hẳn.
// Canvas dùng frameloop="demand": chỉ xin vẽ khung tiếp theo khi còn đang quay,
// nên khi xong hiệu ứng GPU không phải vẽ lại liên tục.
function IntroRig({ children }) {
  const group = useRef();
  const startedAt = useRef(null);
  const reduced = useRef(prefersReducedMotion());

  useFrame((state) => {
    if (!group.current) return;

    if (reduced.current) {
      group.current.rotation.y = INTRO_TO;
      return;
    }

    if (startedAt.current === null) startedAt.current = state.clock.elapsedTime;

    const t = Math.min((state.clock.elapsedTime - startedAt.current) / INTRO_DURATION, 1);
    group.current.rotation.y = INTRO_FROM + (INTRO_TO - INTRO_FROM) * easeOutCubic(t);

    if (t < 1) state.invalidate();
  });

  return (
    <group ref={group} rotation={[0, reduced.current ? INTRO_TO : INTRO_FROM, 0]}>
      {children}
    </group>
  );
}
const RACK = '#9aa6ba';
const SHELF = '#c3ccda';
const BOX = '#ffffff';
const ACCENT = '#1d4ed8';
const FLOOR = '#d4ddef';

function Box({ position, size = [0.8, 0.6, 0.8], color = BOX }) {
  return (
    <mesh position={position}>
      <boxGeometry args={size} />
      <meshStandardMaterial color={color} roughness={0.85} />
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
        <mesh key={`${px}${pz}`} position={[px, 1.4, pz]}>
          <boxGeometry args={[0.08, 2.8, 0.08]} />
          <meshStandardMaterial color={RACK} />
        </mesh>
      ))}
      {levels.map((y, level) => (
        <group key={y}>
          <mesh position={[0, y, 0]}>
            <boxGeometry args={[2.3, 0.06, 1]} />
            <meshStandardMaterial color={SHELF} />
          </mesh>
          {fill[level].map((slot) => (
            <Box key={slot} position={[-0.6 + slot * 0.6, y + 0.33, 0]} size={[0.5, 0.55, 0.7]} />
          ))}
        </group>
      ))}
    </group>
  );
}

// Một ô kệ trống có viền xanh: gợi ý mặt hàng dưới mức tồn tối thiểu
const SLOT_OUTLINE = new BoxGeometry(0.5, 0.55, 0.7);

function LowStockMarker({ position }) {
  return (
    <lineSegments position={position}>
      <edgesGeometry args={[SLOT_OUTLINE]} />
      <lineBasicMaterial color={ACCENT} />
    </lineSegments>
  );
}

export default function WarehouseScene() {
  return (
    <Canvas
      aria-hidden="true"
      orthographic
      frameloop="demand"
      dpr={[1, 2]}
      camera={{ position: [10, 8.5, 10], zoom: 58, near: 0.1, far: 100 }}
    >
      <ambientLight intensity={0.9} />
      <directionalLight position={[6, 10, 4]} intensity={1.4} />

      <IntroRig>
        <mesh rotation={[-Math.PI / 2, 0, 0]} position={[0, -0.02, 0]}>
          <planeGeometry args={[7, 7]} />
          <meshBasicMaterial color={FLOOR} />
        </mesh>

        <Rack x={-1.4} z={-1.6} fill={[[0, 1, 2], [0, 2], [1]]} />
        <Rack x={1.4} z={-1.6} fill={[[0, 1, 2], [0, 2], [0, 1]]} />
        <LowStockMarker position={[1.4, 1.48, -1.6]} />

        {/* Pallet hàng đang nhập kho: điểm nhấn màu duy nhất */}
        <group position={[0.6, 0, 1.4]}>
          <mesh position={[0, 0.08, 0]}>
            <boxGeometry args={[1.8, 0.16, 1.3]} />
            <meshStandardMaterial color={SHELF} />
          </mesh>
          <Box position={[-0.45, 0.46, -0.3]} color={ACCENT} />
          <Box position={[0.45, 0.46, -0.3]} color={ACCENT} />
          <Box position={[-0.45, 0.46, 0.35]} color={BOX} />
          <Box position={[0, 1.06, -0.3]} color={ACCENT} />
        </group>

        <Box position={[-2.2, 0.3, 1.6]} color={BOX} />
      </IntroRig>
    </Canvas>
  );
}
