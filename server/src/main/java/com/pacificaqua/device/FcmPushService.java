package com.pacificaqua.device;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.pacificaqua.domain.DevicePushToken;
import com.pacificaqua.order.OrderDtos.OrderLineResponse;
import com.pacificaqua.order.OrderDtos.OrderResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class FcmPushService {
  private static final Logger log = LoggerFactory.getLogger(FcmPushService.class);

  private final FcmConfig fcmConfig;
  private final DevicePushService devices;

  public FcmPushService(FcmConfig fcmConfig, DevicePushService devices) {
    this.fcmConfig = fcmConfig;
    this.devices = devices;
  }

  @Async
  public void sendNewOrder(OrderResponse order) {
    if (order == null || order.helperId() == null) return;
    sendOrderPush(
        order.helperId(),
        order,
        "ORDER_CREATED",
        "New order · " + customerName(order),
        buildBody(order));
  }

  @Async
  public void sendOrderCancelled(OrderResponse order, Long helperId) {
    if (order == null || helperId == null) return;
    String customer = customerName(order);
    String body =
        order.deliveryAddress() != null && !order.deliveryAddress().isBlank()
            ? order.deliveryAddress().trim()
            : "Removed from today’s queue if no other pending orders";
    sendOrderPush(helperId, order, "ORDER_CANCELLED", "Order cancelled · " + customer, body);
  }

  private void sendOrderPush(
      Long helperId, OrderResponse order, String type, String title, String body) {
    if (!fcmConfig.isReady()) return;

    List<DevicePushToken> tokens = devices.tokensForUser(helperId);
    if (tokens.isEmpty()) {
      log.debug("No FCM tokens for helper {}", helperId);
      return;
    }

    String customer = customerName(order);
    String linesSummary = linesSummary(order.lines());

    for (DevicePushToken row : tokens) {
      try {
        Message.Builder builder =
            Message.builder()
                .setToken(row.getToken())
                .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                .putData("type", type)
                .putData("orderId", String.valueOf(order.id()))
                .putData(
                    "customerId",
                    order.customerId() == null ? "" : String.valueOf(order.customerId()))
                .putData("customerName", customer)
                .putData(
                    "customerAvatarPath",
                    order.customerAvatarPath() == null ? "" : order.customerAvatarPath())
                .putData(
                    "deliveryAddress",
                    order.deliveryAddress() == null ? "" : order.deliveryAddress())
                .putData("mapLink", order.mapLink() == null ? "" : order.mapLink())
                .putData("linesSummary", linesSummary);

        String id = FirebaseMessaging.getInstance().send(builder.build());
        log.info("FCM sent helper={} order={} type={} msg={}", helperId, order.id(), type, id);
      } catch (FirebaseMessagingException e) {
        log.warn(
            "FCM failed helper={} token…{}: {}",
            helperId,
            safeTail(row.getToken()),
            e.getMessage());
        if (shouldDropToken(e)) {
          devices.removeToken(row.getToken());
        }
      } catch (Exception e) {
        log.warn("FCM unexpected error: {}", e.getMessage());
      }
    }
  }

  private static String customerName(OrderResponse order) {
    return order.customerName() != null ? order.customerName() : "Customer";
  }

  private static String buildBody(OrderResponse order) {
    List<String> parts = new ArrayList<>();
    if (order.deliveryAddress() != null && !order.deliveryAddress().isBlank()) {
      parts.add(order.deliveryAddress().trim());
    }
    String lines = linesSummary(order.lines());
    if (!lines.isBlank()) {
      parts.add(lines);
    }
    if (parts.isEmpty()) {
      return "Open Orders to start the visit";
    }
    return String.join(" · ", parts);
  }

  private static String linesSummary(List<OrderLineResponse> lines) {
    if (lines == null || lines.isEmpty()) return "";
    return lines.stream()
        .map(l -> {
          int qty = l.qty() == null ? 1 : l.qty();
          String name = l.productName() == null || l.productName().isBlank() ? "Item" : l.productName();
          return qty + "× " + name;
        })
        .collect(Collectors.joining(", "));
  }

  private static boolean shouldDropToken(FirebaseMessagingException e) {
    MessagingErrorCode code = e.getMessagingErrorCode();
    return code == MessagingErrorCode.UNREGISTERED
        || code == MessagingErrorCode.INVALID_ARGUMENT;
  }

  private static String safeTail(String token) {
    if (token == null || token.length() < 8) return "****";
    return token.substring(token.length() - 8);
  }
}
