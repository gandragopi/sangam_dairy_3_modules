
import 'dart:convert';

import 'package:http/http.dart' as http;
import '../core/config/api_config.dart';

class OrderApiService {
  static String get baseUrl => ApiConfig.baseUrl;

  static const String orderKey = 'guest_cart';

  // ============================================================
  // CREATE ORDER WITH ORDER ITEMS
  // ============================================================

  static Future<Map<String, dynamic>> createOrder({
    required String customerName,
    required String mobile,
    required String address,
    required String city,
    required String pincode,
    required String paymentMethod,
    required double totalAmount,
    required List<Map<String, dynamic>> items,
    String paymentStatus = 'PENDING',
    String? transactionId,
  }) async {
    final fullAddress = [
      address.trim(),
      city.trim(),
      pincode.trim(),
    ].where((value) => value.isNotEmpty).join(', ');

    if (items.isEmpty) {
      throw Exception('Cannot create an order without items.');
    }

    final orderItems = items.map((item) {
      final productId = _toInt(
        item['productId'] ?? item['id'],
      );

      final productName = (
          item['productName'] ?? item['name'] ?? 'Product'
      ).toString();

      final price = _toDouble(item['price']);
      final quantity = _toInt(item['quantity']);

      if (productId <= 0 || quantity <= 0 || price < 0) {
        throw Exception('Invalid product details in cart.');
      }

      return {
        'productId': productId,
        'productName': productName,
        'quantity': quantity,
        'price': price,
        'image': item['image']?.toString() ?? '',
        'packSize': item['packSize']?.toString() ?? '',
      };
    }).toList();

    final requestBody = {
      'orderKey': orderKey,
      'customerName': customerName,
      'phone': mobile,
      'address': fullAddress,
      'paymentMethod': paymentMethod,
      'paymentStatus': paymentStatus,
      if (transactionId != null) 'transactionId': transactionId,
      'totalAmount': totalAmount,
      'items': orderItems,
    };

    final response = await http.post(
      Uri.parse('$baseUrl/api/orders'),
      headers: const {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
      },
      body: jsonEncode(requestBody),
    );

    if (response.statusCode != 200) {
      throw Exception(
        'Failed to create order. '
            'Status: ${response.statusCode}, '
            'Response: ${response.body}',
      );
    }

    final dynamic data = jsonDecode(response.body);

    if (data is! Map) {
      throw Exception('Invalid order response.');
    }

    return Map<String, dynamic>.from(data);
  }

  // ============================================================
  // GET ALL ORDERS
  // ============================================================

  static Future<List<Map<String, dynamic>>> getOrders() async {
    final response = await http.get(
      Uri.parse('$baseUrl/api/orders'),
      headers: const {
        'Accept': 'application/json',
      },
    );

    if (response.statusCode != 200) {
      throw Exception(
        'Failed to load orders. '
            'Status: ${response.statusCode}',
      );
    }

    final dynamic data = jsonDecode(response.body);

    if (data is! List) {
      return [];
    }

    final List<Map<String, dynamic>> orders = [];

    for (final item in data) {
      if (item is! Map) {
        continue;
      }

      final order = Map<String, dynamic>.from(item);

      // Keep orders belonging to this guest cart.
      if (order['orderKey']?.toString() != orderKey) {
        continue;
      }

      final String? orderId = order['id']?.toString();

      if (orderId == null || orderId.isEmpty) {
        continue;
      }

      final details = await getOrderDetails(orderId);

      order['items'] = details['items'] ?? [];

      orders.add(order);
    }

    return orders;
  }

  // ============================================================
  // GET ORDER DETAILS BY STRING ORDER ID
  // ============================================================

  static Future<Map<String, dynamic>> getOrderDetails(
      String orderId,
      ) async {
    final response = await http.get(
      Uri.parse('$baseUrl/api/orders/$orderId'),
      headers: const {
        'Accept': 'application/json',
      },
    );

    if (response.statusCode != 200) {
      throw Exception(
        'Failed to load order details. '
            'Status: ${response.statusCode}',
      );
    }

    final dynamic data = jsonDecode(response.body);

    if (data is! Map) {
      throw Exception('Invalid order details response.');
    }

    return Map<String, dynamic>.from(data);
  }

  // ============================================================
  // GET ORDER ITEMS
  // ============================================================

  static Future<List<Map<String, dynamic>>> getOrderItems(
      String orderId,
      ) async {
    final details = await getOrderDetails(orderId);

    final dynamic data = details['items'];

    if (data is! List) {
      return [];
    }

    return data.whereType<Map>().map((item) {
      final raw = Map<String, dynamic>.from(item);

      return <String, dynamic>{
        'orderId': raw['orderId'],
        'productId': raw['productId'],
        'name': raw['productName'] ?? 'Product',
        'productName': raw['productName'] ?? 'Product',
        'image': raw['image'] ?? '',
        'packSize': raw['packSize'] ?? '',
        'price': _toDouble(raw['unitPrice']),
        'quantity': _toInt(raw['quantity']),
      };
    }).toList();
  }

  // ============================================================
  // NUMBER HELPERS
  // ============================================================

  static double _toDouble(dynamic value) {
    if (value is num) {
      return value.toDouble();
    }

    return double.tryParse(
      value?.toString() ?? '',
    ) ??
        0;
  }

  static int _toInt(dynamic value) {
    if (value is num) {
      return value.toInt();
    }

    return int.tryParse(
      value?.toString() ?? '',
    ) ??
        0;
  }
}
