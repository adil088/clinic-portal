import { useEffect, useState } from 'react'
import { keepFresh, signOutIdle } from '../api/client'
import { IDLE_LIMIT_MS, IDLE_WARNING_MS, idleFor, idleTooLong, markActive } from '../lib/idle'
import { Clock } from './icons'

const ACTIVITY = ['pointermove', 'pointerdown', 'keydown', 'input', 'wheel', 'touchmove'] as const

/** Signs out after 10 minutes without mouse, keyboard or touch, and says so one minute before. */
export function IdleGuard() {
  const [secondsLeft, setSecondsLeft] = useState<number | null>(null)

  useEffect(() => {
    const check = () => {
      if (idleTooLong()) {
        signOutIdle()
        return
      }
      const left = IDLE_LIMIT_MS - idleFor()
      setSecondsLeft(left <= IDLE_WARNING_MS ? Math.ceil(left / 1000) : null)
    }
    const active = () => {
      // after the computer slept, the first movement comes before the timer: it must not revive the session
      if (!idleTooLong() && idleFor() > 1000) {
        markActive()
        keepFresh()
      }
      check()
    }
    check()
    const timer = setInterval(check, 1000)
    ACTIVITY.forEach((type) => window.addEventListener(type, active, { capture: true, passive: true }))
    document.addEventListener('visibilitychange', check)
    return () => {
      clearInterval(timer)
      ACTIVITY.forEach((type) => window.removeEventListener(type, active, { capture: true }))
      document.removeEventListener('visibilitychange', check)
    }
  }, [])

  if (secondsLeft === null) return null
  // it takes no focus: whoever comes back can go on typing where they were
  return (
    <div className="idle" role="alert">
      <Clock />
      <div>
        <strong>Are you still there?</strong>
        <span className="sr">You will be signed out in less than a minute. Press any key to stay signed in.</span>
        <span aria-hidden="true">You will be signed out in {secondsLeft} {secondsLeft === 1 ? 'second' : 'seconds'}. What is not saved will be lost.</span>
      </div>
      <button type="button">Stay signed in</button>
    </div>
  )
}
