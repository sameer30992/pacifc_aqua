import { Client } from '@stomp/stompjs'
import { useOrdersInboxStore } from '@/stores/ordersInbox'

let client = null
let subscribedUserId = null

function wsUrl() {
  const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${proto}//${window.location.host}/ws`
}

export function connectOrderNotifications(userId) {
  if (!userId) return
  if (client && subscribedUserId === userId && client.active) return

  disconnectOrderNotifications()
  subscribedUserId = userId
  const inbox = useOrdersInboxStore()

  client = new Client({
    brokerURL: wsUrl(),
    reconnectDelay: 4000,
    heartbeatIncoming: 10000,
    heartbeatOutgoing: 10000,
    onConnect: () => {
      client.subscribe(`/topic/helpers/${userId}/orders`, (message) => {
        try {
          const body = JSON.parse(message.body)
          if (body?.type === 'ORDER_CREATED') inbox.onCreatedEvent(body)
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
