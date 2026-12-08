import { Client } from '@stomp/stompjs'
import { useOrdersInboxStore } from '@/stores/ordersInbox'
import { useBearerAuth } from '@/utils/appTarget'
import { getAccessToken } from '@/utils/tokenStorage'

let client = null
let subscribedUserId = null

/**
 * Field APK WebView host is Capacitor `localhost` — always prefer VITE_API_BASE
 * (same origin as HTTP) so STOMP reaches the real API broker.
 */
function wsUrl() {
  const apiBase = (import.meta.env.VITE_API_BASE || '').replace(/\/$/, '')
  if (apiBase) {
    try {
      const u = new URL(apiBase)
      const wsProto = u.protocol === 'https:' ? 'wss:' : 'ws:'
      return `${wsProto}//${u.host}/ws`
    } catch {
      /* fall through to page origin */
    }
  }
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${proto}//${window.location.host}/ws`
}

function connectHeaders() {
  if (!useBearerAuth()) return {}
  const token = getAccessToken()
  return token ? { Authorization: `Bearer ${token}` } : {}
}

export function connectOrderNotifications(userId) {
  if (!userId) return
  if (client && subscribedUserId === userId && client.active) return

  disconnectOrderNotifications()
  subscribedUserId = userId
  const inbox = useOrdersInboxStore()

  client = new Client({
    brokerURL: wsUrl(),
    connectHeaders: connectHeaders(),
    reconnectDelay: 4000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    beforeConnect: () => {
      if (client) client.connectHeaders = connectHeaders()
    },
    onConnect: () => {
      client.subscribe(`/topic/helpers/${userId}/orders`, (message) => {
        try {
          const body = JSON.parse(message.body)
          if (body?.type === 'ORDER_CREATED') inbox.onCreatedEvent(body)
          else if (body?.type === 'ORDER_CANCELLED') inbox.onCancelledEvent(body)
          else inbox.refresh()
        } catch {
          inbox.refresh()
        }
      })
    },
  })
  client.activate()
}

export function disconnectOrderNotifications() {
  if (client) {
    try {
      client.deactivate()
    } catch {
      /* ignore */
    }
  }
  client = null
  subscribedUserId = null
}
