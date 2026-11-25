import { useEffect, useRef } from 'react'
import type { ReactNode } from 'react'

/** Fades and slides its children into view the first time they scroll on screen. `delay` staggers siblings. */
export default function Reveal({
  children,
  delay = 0,
  className = '',
  from = 'bottom',
  as: Tag = 'div',
}: {
  children: ReactNode
  delay?: number
  from?: 'bottom' | 'left' | 'right'
  className?: string
  as?: 'div' | 'section' | 'li' | 'p' | 'h2'
}) {
  const ref = useRef<HTMLElement>(null)
  useEffect(() => {
    const el = ref.current
    if (!el) return
    if (!('IntersectionObserver' in window)) {
      el.classList.add('is-visible')
      return
    }
    const io = new IntersectionObserver(
      (entries) => {
        for (const e of entries) {
          if (e.isIntersecting) {
            e.target.classList.add('is-visible')
            io.unobserve(e.target)
          }
        }
      },
      { threshold: 0.08, rootMargin: '0px 0px -8% 0px' },
    )
    io.observe(el)
    return () => io.disconnect()
  }, [])
  return (
    <Tag ref={ref as never} data-from={from} className={`reveal ${className}`} style={{ ['--d' as string]: `${delay}ms` }}>
      {children}
    </Tag>
  )
}
