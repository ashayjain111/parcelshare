import { Canvas, useFrame } from '@react-three/fiber'
import { useRef } from 'react'
import type { PointerEvent, RefObject } from 'react'
import type * as THREE from 'three'
import { currentMotion } from '../motion'
import { Dust, ParcelModel, Studio } from './parts'

type Hover = { active: boolean; x: number; y: number }
const BASE_SCALE = 1.28

const pieces = [
  { name: 'documents', x: -0.93, y: 0.71, z: 0.15, angle: 0.25 },
  { name: 'box', x: 0.84, y: 0.76, z: -0.08, angle: -0.24 },
  { name: 'envelope', x: 0.06, y: 0.02, z: 0.52, angle: -0.17 },
  { name: 'sweets', x: -0.83, y: -0.75, z: 0.19, angle: 0.12 },
  { name: 'clothes', x: 0.83, y: -0.74, z: 0.06, angle: -0.13 },
] as const

function Block({ size, position = [0, 0, 0], color }: { size: [number, number, number]; position?: [number, number, number]; color: string }) {
  return <mesh position={position}><boxGeometry args={size} /><meshStandardMaterial color={color} roughness={0.48} /></mesh>
}

function Piece({ name }: { name: typeof pieces[number]['name'] }) {
  switch (name) {
    case 'documents':
      return <>
        <Block size={[0.52, 0.65, 0.05]} position={[-0.07, -0.06, -0.04]} color="#8a65ed" />
        <Block size={[0.49, 0.64, 0.055]} color="#fff6df" />
        {[0.14, 0.01, -0.12].map(y => <Block key={y} size={[0.29, 0.027, 0.014]} position={[0, y, 0.035]} color="#6a51ba" />)}
      </>
    case 'box':
      return <>
        <Block size={[0.57, 0.51, 0.45]} color="#f2a451" />
        <Block size={[0.61, 0.1, 0.48]} position={[0, 0.22, 0]} color="#ffc76a" />
        <Block size={[0.13, 0.53, 0.02]} position={[0, 0, 0.243]} color="#fff0bf" />
      </>
    case 'envelope':
      return <>
        <Block size={[0.76, 0.45, 0.11]} color="#65dfd0" />
        <mesh position={[0, 0.115, 0.065]} rotation-z={Math.PI}>
          <circleGeometry args={[0.32, 3]} /><meshStandardMaterial color="#138f9c" />
        </mesh>
        <Block size={[0.23, 0.09, 0.02]} position={[0.18, -0.11, 0.065]} color="#e1fff4" />
      </>
    case 'sweets':
      return <>
        <Block size={[0.62, 0.39, 0.12]} position={[0, 0, -0.06]} color="#d63a74" />
        {[-0.19, 0, 0.19].map((x, i) => <mesh key={x} position={[x, 0.02, 0.045]} scale={[1, 1, 0.55]}>
          <sphereGeometry args={[0.085, 20, 12]} /><meshStandardMaterial color={['#ffed7d', '#ffaf9a', '#ffc861'][i]} />
        </mesh>)}
      </>
    case 'clothes':
      return <>
        <Block size={[0.61, 0.33, 0.19]} position={[0, -0.06, -0.06]} color="#6c54df" />
        <Block size={[0.54, 0.31, 0.17]} position={[0.03, 0.02, 0.09]} color="#ff86aa" />
        <Block size={[0.52, 0.025, 0.015]} position={[0.03, 0.105, 0.181]} color="#ffe2ef" />
      </>
  }
}

function Spinner({ pointer }: { pointer: RefObject<Hover> }) {
  const g = useRef<THREE.Group>(null)
  const fragments = useRef<THREE.Group>(null)
  const amount = useRef(0)
  useFrame(({ clock }, delta) => {
    const group = g.current
    const burst = fragments.current
    if (!group || !burst) return
    const fullMotion = currentMotion() === 'full'
    const hover = pointer.current
    const blend = fullMotion ? 1 - Math.exp(-Math.min(delta, 0.05) * 10) : 1
    const target = fullMotion && hover.active ? 1 : 0
    amount.current += (target - amount.current) * blend
    const warp = amount.current
    const sway = fullMotion ? Math.sin(clock.elapsedTime * 0.5) * 0.12 : 0
    group.position.x += (sway + hover.x * 0.15 * warp - group.position.x) * blend
    group.rotation.x += (-hover.y * 0.32 * warp - group.rotation.x) * blend
    group.rotation.y += (hover.x * 0.46 * warp - group.rotation.y) * blend
    group.rotation.z += ((0.08 - hover.x * 0.19) * warp - group.rotation.z) * blend
    const collapse = Math.max(0, 1 - warp * 1.15)
    group.visible = collapse > 0.01
    group.scale.set(BASE_SCALE * collapse * (1 + warp * 0.65), BASE_SCALE * collapse * (1 - warp * 0.2), BASE_SCALE * collapse)
    burst.visible = warp > 0.01
    burst.rotation.set(-hover.y * warp * 0.22, hover.x * warp * 0.28, 0)
    burst.children.forEach((fragment, index) => {
      const piece = pieces[index]
      const spread = Math.max(0, Math.min(1, (warp - index * 0.035) / (1 - index * 0.035)))
      const float = Math.sin(clock.elapsedTime * 1.8 + index * 1.3) * 0.06 * spread
      fragment.position.set(piece.x * spread, piece.y * spread + float, piece.z * spread)
      fragment.rotation.set(spread * (0.18 + float), spread * (index % 2 ? -0.38 : 0.28), piece.angle * spread)
      fragment.scale.setScalar(spread)
    })
  })
  return <>
    <group ref={g} scale={BASE_SCALE}><ParcelModel spin={0.45} /></group>
    <group ref={fragments} visible={false}>
      {pieces.map(piece => <group key={piece.name} scale={0}><Piece name={piece.name} /></group>)}
    </group>
  </>
}

export default function MiniParcel() {
  const pointer = useRef<Hover>({ active: false, x: 0, y: 0 })
  const cursor = useRef<HTMLSpanElement>(null)
  function move(event: PointerEvent<HTMLDivElement>) {
    if (event.pointerType === 'touch') return
    const bounds = event.currentTarget.getBoundingClientRect()
    const x = event.clientX - bounds.left
    const y = event.clientY - bounds.top
    pointer.current = {
      active: true,
      x: 2 * x / bounds.width - 1,
      y: 1 - 2 * y / bounds.height,
    }
    if (cursor.current) {
      cursor.current.style.transform = `translate3d(${x}px, ${y}px, 0)`
      cursor.current.dataset.active = 'true'
    }
  }
  const reset = () => {
    pointer.current.active = false
    if (cursor.current) delete cursor.current.dataset.active
  }
  return (
    <div className="relative h-full w-full" onPointerMove={move} onPointerLeave={reset} onPointerCancel={reset}>
      <Canvas dpr={[1, 2]} camera={{ fov: 40, position: [0, 0.4, 5.4] }} gl={{ antialias: true, alpha: true }}>
        <ambientLight intensity={0.9} />
        <directionalLight position={[3, 5, 4]} intensity={1.5} color="#ffffff" />
        <Studio />
        <Dust count={420} box={[-5, 5, -3, 3, -4, 2]} size={0.03} />
        <Spinner pointer={pointer} />
      </Canvas>
      <span aria-hidden ref={cursor} className="parcel-cursor"><span /></span>
    </div>
  )
}
