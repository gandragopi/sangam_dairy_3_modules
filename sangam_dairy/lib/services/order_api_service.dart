import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import '../core/config/api_config.dart';
import 'cart_service.dart';

class OrderApiService {
  static String get baseUrl => ApiConfig.baseUrl;

  // ============================================================
  // CUSTOMER PHONE (ORDERS ARE SAVED AND LISTED BY IT)
  // ============================================================

  /// Last 10 digits of [value], so "+91 98765 43210" matches "9876543210".
  static String normalizePhone(String? value) {
    final digits = (value ?? '').replaceAll(RegExp(r'\D'), '');
    return digits.length > 10 ? digits.substring(digits.length - 10) : digits;
  }

  /// The logged-in customer's mobile number, or '' if none is saved.
  static Future<String> customerPhone() async {
    final prefs = await SharedPreferences.getInstance();
    return normalizePhone(prefs.getString('sangam_customer_mobile'));
  }

  // ============================================================
  // CREATE ORDER FROM THE CART
  // ============================================================

  /// Places an order from the customer's cart. The backend takes the items
  /// and prices from the saved cart, works out the total and empties the
  /// cart.
  static Future<Map<String, dynamic>> createOrder({
    required String customerName,
    required String mobile,
    required String address,
    required String city,
    required String pincode,
    required String paymentMethod,
    double deliveryCharge = 0,
  }) async {
    final deliveryPhone = normalizePhone(mobile);
    final accountPhone = await customerPhone();

    // Orders are listed by the account's phone, so save them under it.
    // A different delivery number is kept with the address.
    final orderPhone = accountPhone.length == 10 ? accountPhone : deliveryPhone;

    final addressParts = [
      address.trim(),
      city.trim(),
      pincode.trim(),
    ].where((value) => value.isNotEmpty).toList();
    if (deliveryPhone.isNotEmpty && deliveryPhone != orderPhone) {
      addressParts.add('Ph: $deliveryPhone');
    }

    final response = await http.post(
      Uri.parse('$baseUrl/api/orders/checkout'),
      headers: const {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
      },
      body: jsonEncode({
        'cartKey': await CartService.cartKey(),
        'customerName': customerName.trim(),
        'phone': orderPhone,
        'address': addressParts.join(', '),
        'paymentMethod': paymentMethod,
        'deliveryCharge': deliveryCharge,
      }),
    );

    if (response.statusCode != 200) {
      String message = 'Failed to create order. Status: ${response.statusCode}';
      try {
        final dynamic body = jsonDecode(response.body);
        if (body is Map && body['message'] != null) {
          message = body['message'].toString();
        }
      } catch (_) {}
      throw Exception(message);
    }

    final dynamic data = jsonDecode(response.body);

    if (data is! Map) {
      throw Exception('Invalid order response.');
    }

    return Map<String, dynamic>.from(data);
  }

  // ============================================================
  // GET THIS CUSTOMER'S ORDERS
  // ============================================================

  static Future<List<Map<String, dynamic>>> getOrders() async {
    final phone = await customerPhone();
    if (phone.length != 10) {
      return [];
    }

    final response = await http.get(
      Uri.parse('$baseUrl/api/orders/customer/$phone'),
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

      // Order IDs are text, such as "ORD-1A2B3C4D".
      final orderId = order['id']?.toString() ?? '';
      if (orderId.isEmpty) {
        continue;
      }

      // Get products/items belonging to this order.
      order['items'] = await getOrderItems(orderId);

      orders.add(order);
    }

    // Newest first.
    orders.sort((a, b) => (b['createdAt']?.toString() ?? '')
        .compareTo(a['createdAt']?.toString() ?? ''));

    return orders;
  }

  // ============================================================
  // GET ORDER ITEMS
  // ============================================================

  static Future<List<Map<String, dynamic>>> getOrderItems(
      String orderId,
      ) async {
    final response = await http.get(
      Uri.parse('$baseUrl/api/orders/${Uri.encodeComponent(orderId)}/items'),
      headers: const {
        'Accept': 'application/json',
      },
    );

    if (response.statusCode != 200) {
      throw Exception(
        'Failed to load order items. '
            'Status: ${response.statusCode}',
      );
    }

    final dynamic data = jsonDecode(response.body);

    if (data is! List) {
      return [];
    }

    return data
        .whereType<Map>()
        .map<Map<String, dynamic>>((item) {
      final raw = Map<String, dynamic>.from(item);

      return {
        'id': raw['id'],
        'productId': raw['productId'],
        'name': raw['productName'] ??
            raw['name'] ??
            'Product',
        'productName': raw['productName'] ??
            raw['name'] ??
            'Product',
        'image': raw['image'] ?? '',
        'packSize': raw['packSize'] ?? '',
        'price': _toDouble(raw['price']),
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
        1;
  }
}
