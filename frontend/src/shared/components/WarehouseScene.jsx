import { Canvas } from '@react-three/fiber';
import { BoxGeometry } from 'three';

// Cảnh kho tĩnh, chỉ để trang trí (aria-hidden). Màu lấy theo DESIGN.md.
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
    </Canvas>
  );
}
