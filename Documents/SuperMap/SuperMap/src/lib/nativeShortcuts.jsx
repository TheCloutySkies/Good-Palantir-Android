/**
 * Recent Batman cases become Android home screen shortcuts.
 *
 * The five quick actions are static entries in res/xml/shortcuts.xml; the
 * recent cases are dynamic shortcuts kept in step with the case store here.
 */
import { useEffect } from 'react'
import { registerPlugin } from '@capacitor/core'
import { isAndroidNativeApp } from './nativePlatform'
import { localCases, subscribeCases } from '../features/batman/caseStore'
import { useSuperMapAccount } from '../features/accounts/SuperMapAccounts'

const GoodPhone = registerPlugin('GoodPhone')

export default function NativeShortcuts() {
  const account = useSuperMapAccount()
  const owner = account?.user?.uid || 'local'

  useEffect(() => {
    if (!isAndroidNativeApp()) return undefined
    let alive = true
    const push = (rows) => {
      if (!alive) return
      const cases = (Array.isArray(rows) ? rows : [])
        .slice(0, 4)
        .map((row) => ({ id: String(row?.id || ''), title: String(row?.title || 'Untitled case') }))
        .filter((row) => row.id)
      GoodPhone.setRecentCases({ cases }).catch(() => {})
    }
    push(localCases(owner))
    const stop = subscribeCases(owner, (rows) => push(rows))
    return () => {
      alive = false
      stop?.()
    }
  }, [owner])

  return null
}
