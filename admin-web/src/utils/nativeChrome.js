import { Capacitor } from '@capacitor/core'
import { StatusBar, Style } from '@capacitor/status-bar'
import { isFieldTarget, isNativeShell } from '@/utils/appTarget'

/** Keep field UI clear of Android/iOS system bars. */
export async function applyNativeChrome() {
  if (!isFieldTarget() && !isNativeShell()) return
  if (!Capacitor.isNativePlatform()) return

  document.documentElement.classList.add('is-native')
  document.body.classList.add('is-native')

  try {
    await StatusBar.setOverlaysWebView({ overlay: false })
    await StatusBar.setBackgroundColor({ color: '#7c6cf0' })
    await StatusBar.setStyle({ style: Style.Light })
  } catch {
    /* Plugin missing / unsupported — CSS safe-area still applies. */
  }
}
