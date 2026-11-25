import { useRef, useState } from 'react'

// Pexels footage: 5259952 (city traffic), 12069759 (cars), 6595417 (train),
// 6715779 (parcel handoff), 5977121 (handshake), 5226464 (QR scan).
// License: https://www.pexels.com/license/
const clips = [
  { name: 'traffic', limit: 3.5 },
  { name: 'cars', limit: 3.5 },
  { name: 'train', limit: 3.5 },
  { name: 'handoff', limit: 4.5 },
  { name: 'handshake', limit: 4 },
  { name: 'qr', limit: 4.5 },
]

export default function StreetBackground() {
  const [sequence, setSequence] = useState<{ current: number | null; previous: number | null }>({ current: 0, previous: null })
  const failed = useRef(new Set<number>())

  function advance(index: number, hasError = false) {
    if (hasError) failed.current.add(index)
    let next = (index + 1) % clips.length
    while (next !== index && failed.current.has(next)) next = (next + 1) % clips.length
    const current = next === index ? null : next
    setSequence(state => state.current === index ? {
      current,
      previous: current === null ? null : hasError ? state.previous : index,
    } : state)
  }

  const visible = [sequence.previous, sequence.current].filter(index => index !== null)
  return (
    <div className="street-motion" aria-hidden="true">
      {visible.map(index => (
        <video
          key={index}
          src={`/parcelshare-${clips[index].name}.mp4`}
          autoPlay
          muted
          playsInline
          preload="metadata"
          onPlaying={(event) => { event.currentTarget.dataset.playing = 'true' }}
          onTransitionEnd={(event) => {
            if (event.propertyName === 'opacity' && event.currentTarget.dataset.playing) {
              setSequence(state => state.current === index && state.previous !== null ? { ...state, previous: null } : state)
            }
          }}
          onTimeUpdate={(event) => {
            const limit = clips[index].limit
            if (sequence.current === index && event.currentTarget.currentTime >= limit) {
              event.currentTarget.pause()
              advance(index)
            }
          }}
          onEnded={() => advance(index)}
          onError={() => advance(index, true)}
        />
      ))}
    </div>
  )
}
