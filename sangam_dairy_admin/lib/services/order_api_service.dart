import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../models/order.dart';
import 'auth_service.dart';

class OrderApiService {
  static final OrderApiService _instance = OrderApiService._internal();

  factory OrderApiService() => _instance;

  OrderApiService._internal();

  String baseUrl = 'http://localhost:8081/api/admin/orders';

  bool isLiveServerConnected = false;

  // JWT authentication headers
  Map<String, String> get _headers {
    final token = AuthService().token;

    if (token == null || token.isEmpty) {
      throw Exception('Authentication token missing. Please login again.');
    }

    return {
      'Content-Type': 'application/json',
      'Accept': 'application/json',
      'Authorization': 'Bearer $token',
    };
  }

  // Send request, handle unauthorized response and track connectivity
  Future<http.Response> _sendRequest(
    Future<http.Response> Function() request, {
    required String? requestToken,
  }) async {
    try {
      final response = await request().timeout(const Duration(seconds: 10));

      isLiveServerConnected = true;

      AuthService().handleUnauthorizedResponse(
        response,
        requestToken: requestToken,
      );

      if (kDebugMode) {
        debugPrint('Order API response: ${response.statusCode}');
      }

      return response;
    } catch (e) {
      isLiveServerConnected = false;

      if (kDebugMode) {
        debugPrint('Order API connection error: $e');
      }

      rethrow;
    }
  }

  // Handle unsuccessful HTTP responses
  void _checkResponse(http.Response response, List<int> expectedStatuses) {
    if (expectedStatuses.contains(response.statusCode)) {
      return;
    }

    String message;

    switch (response.statusCode) {
      case 400:
        message = 'Invalid order details or status.';
        break;
      case 401:
        message = 'Session expired. Please login again.';
        break;
      case 403:
        message = 'You do not have permission to manage orders.';
        break;
      case 404:
        message = 'Order not found.';
        break;
      case 502:
      case 503:
        message = 'Main Backend service is unavailable.';
        break;
      default:
        message = 'Order API failed with status ${response.statusCode}.';
    }

    if (response.body.isNotEmpty) {
      message = '$message\n${response.body}';
    }

    throw Exception(message);
  }

  // Extract order list from API response
  List<dynamic> _extractOrderList(dynamic decoded) {
    if (decoded is List) {
      return decoded;
    }

    if (decoded is Map<String, dynamic>) {
      if (decoded['content'] is List) {
        return decoded['content'];
      }

      if (decoded['data'] is List) {
        return decoded['data'];
      }

      if (decoded['orders'] is List) {
        return decoded['orders'];
      }
    }

    throw Exception('Invalid orders response from backend.');
  }

  // Extract one order from API response
  Map<String, dynamic> _extractOrder(dynamic decoded) {
    if (decoded is Map<String, dynamic>) {
      if (decoded['data'] is Map) {
        return Map<String, dynamic>.from(decoded['data']);
      }

      if (decoded['order'] is Map) {
        return Map<String, dynamic>.from(decoded['order']);
      }

      return decoded;
    }

    throw Exception('Invalid order response from backend.');
  }

  // 1. GET /api/admin/orders
  Future<List<Order>> getOrders() async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.get(Uri.parse(baseUrl), headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);
    final rawOrders = _extractOrderList(decoded);

    return rawOrders
        .map<Order>((item) => Order.fromJson(Map<String, dynamic>.from(item)))
        .toList();
  }

  // 2. GET /api/admin/orders/{id}
  Future<Order> getOrderById(String id) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.get(
        Uri.parse('$baseUrl/${Uri.encodeComponent(id)}'),
        headers: _headers,
      ),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    return Order.fromJson(_extractOrder(decoded));
  }

  // 3. PATCH /api/admin/orders/{id}/status
  Future<void> updateOrderStatus(String orderId, String newStatus) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.patch(
        Uri.parse('$baseUrl/${Uri.encodeComponent(orderId)}/status'),
        headers: _headers,
        body: jsonEncode({'status': newStatus}),
      ),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);
  }
}
