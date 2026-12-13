import { Capacitor } from '@capacitor/core'
import { PushNotifications } from '@capacitor/push-notifications'
import http from '@/api/http'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { isFieldTarget, isNativeShell } from '@/utils/appTarget'

let started = false
let lastToken = ''

function pushData(notification) {
  const raw = notification?.data
  if (!raw || typeof raw !== 'object') return {}
  // Capacitor may nest FCM data under `data` again on some Android builds.
  if (raw.data && typeof raw.data === 'object') return { ...raw, ...raw.data }
  return raw
}

function applyForegroundPush(notification) {
  const data = pushData(notification)
  const type = data.type || data.eventType
  if (!type) return
  const inbox = useOrdersInboxStore()
  const orderId = data.orderId != null ? Number(data.orderId) : null
  if (!orderId) {
    inbox.refresh().catch(() => {})
    return
  }
  if (type === 'ORDER_CREATED') {
    inbox.onCreatedEvent({
      orderId,
      customerId: data.customerId != null && data.customerId !== '' ? Number(data.customerId) : null,
      customerName: data.customerName || 'Customer',
      customerAvatarPath: data.customerAvatarPath || '',
      scheduledAt: data.scheduledAt || null,
      deliveryAddress: data.deliveryAddress || '',
      mapLink: data.mapLink || '',
      createdAt: data.createdAt || new Date().toISOString(),
      lines: [],
    })
    return
  }
  if (type === 'ORDER_CANCELLED') {
    inbox.onCancelledEvent({
      orderId,
      customerId: data.customerId != null && data.customerId !== '' ? Number(data.customerId) : null,
      customerName: data.customerName || 'Customer',
      customerAvatarPath: data.customerAvatarPath || '',
      deliveryAddress: data.deliveryAddress || '',
    })
  }
}

/**
 * Register FCM token with API (Android field APK). No-op in browser.
 * @param {{ onOpenOrders?: () => void }} [opts]
 */
function pushEnabled() {
  // Without android/app/google-services.json, Capacitor PushNotifications.register()
  // throws on a native thread and kills the whole APK (FirebaseApp not initialized).
  const flag = String(import.meta.env.VITE_PUSH_ENABLED || '').toLowerCase()
  return flag === '1' || flag === 'true' || flag === 'yes'
}

export async function startPushNotifications(opts = {}) {
  if (!isFieldTarget() && !isNativeShell()) return
  if (!Capacitor.isNativePlatform()) return
  if (!pushEnabled()) {
    console.info('[push] skipped — set VITE_PUSH_ENABLED=true and add google-services.json')
    return
  }
  if (started) return
  started = true

  try {
    let perm = await PushNotifications.checkPermissions()
    if (perm.receive === 'prompt' || perm.receive === 'prompt-with-rationale') {
      perm = await PushNotifications.requestPermissions()
    }
    if (perm.receive !== 'granted') {
      console.warn('[push] permission not granted', perm.receive)
      started = false
      return
    }

    await PushNotifications.addListener('registration', async ({ value }) => {
      if (!value || value === lastToken) return
      lastToken = value
      try {
        await http.post('/devices/push-token', {
          token: value,
          platform: Capacitor.getPlatform() || 'android',
        })
      } catch (err) {
        console.warn('[push] token register failed', err?.message || err)
      }
    })

    await PushNotifications.addListener('registrationError', (err) => {
      console.warn('[push] registration error', err?.error || err)
    })

    await PushNotifications.addListener('pushNotificationActionPerformed', () => {
      if (typeof opts.onOpenOrders === 'function') opts.onOpenOrders()
    })

    await PushNotifications.addListener('pushNotificationReceived', (event) => {
      // Foreground backup when STOMP is down / reconnecting.
      try {
        applyForegroundPush(event?.notification || event)
      } catch (err) {
        console.warn('[push] foreground handle failed', err?.message || err)
      }
    })

    await PushNotifications.register()
  } catch (err) {
    console.warn('[push] setup failed', err?.message || err)
    started = false
  }
}

export async function stopPushNotifications() {
  if (!lastToken) return
  try {
    await http.delete('/devices/push-token', {
      data: { token: lastToken, platform: Capacitor.getPlatform() || 'android' },
    })
  } catch {
    /* ignore */
  }
  lastToken = ''
}
