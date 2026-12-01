import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../models/payment.dart';
import 'auth_service.dart';

class PaymentApiService {
  static final PaymentApiService _instance = PaymentApiService._internal();

  factory PaymentApiService() => _instance;

  PaymentApiService._internal();

  String baseUrl = 'http://localhost:8081/api/admin/payments';

  bool isLiveServerConnected = false;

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
        debugPrint('Payment API response: ${response.statusCode}');
      }

      return response;
    } catch (e) {
      isLiveServerConnected = false;

      if (kDebugMode) {
        debugPrint('Payment API connection error: $e');
      }

      rethrow;
    }
  }

  void _checkResponse(http.Response response, List<int> expectedStatuses) {
    if (expectedStatuses.contains(response.statusCode)) {
      return;
    }

    String message;

    switch (response.statusCode) {
      case 400:
        message = 'Invalid payment filters or request details.';
        break;
      case 401:
        message = 'Session expired. Please login again.';
        break;
      case 403:
        message = 'You do not have permission to view payments.';
        break;
      case 404:
        message = 'Payment record not found.';
        break;
      case 502:
      case 503:
        message = 'Main Backend service is unavailable.';
        break;
      default:
        message = 'Payment API failed with status ${response.statusCode}.';
    }

    if (response.body.isNotEmpty) {
      message = '$message\n${response.body}';
    }

    throw Exception(message);
  }

  List<dynamic> _extractPaymentList(dynamic decoded) {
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

      if (decoded['payments'] is List) {
        return decoded['payments'];
      }
    }

    throw Exception('Invalid payments response from backend.');
  }

  Map<String, dynamic> _extractMap(dynamic decoded) {
    if (decoded is Map<String, dynamic>) {
      if (decoded['data'] is Map) {
        return Map<String, dynamic>.from(decoded['data']);
      }

      if (decoded['payment'] is Map) {
        return Map<String, dynamic>.from(decoded['payment']);
      }

      return decoded;
    }

    throw Exception('Invalid payment response from backend.');
  }

  // GET /api/admin/payments
  Future<List<PaymentRecord>> getPayments({
    String period = 'ALL',
    String method = 'ALL',
    String status = 'ALL',
    String search = '',
  }) async {
    final requestToken = AuthService().token;

    final uri = Uri.parse(baseUrl).replace(
      queryParameters: {
        'period': period,
        'method': method,
        'status': status,
        'search': search.trim(),
      },
    );

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);
    final rawPayments = _extractPaymentList(decoded);

    return rawPayments
        .map((item) => PaymentRecord.fromJson(Map<String, dynamic>.from(item)))
        .toList();
  }

  // GET /api/admin/payments/summary
  Future<PaymentSummary> getPaymentSummary({String period = 'ALL'}) async {
    final requestToken = AuthService().token;

    final uri = Uri.parse('$baseUrl/summary')
        .replace(queryParameters: {'period': period});

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    return PaymentSummary.fromJson(_extractMap(decoded));
  }

  // GET /api/admin/payments/{orderId}
  Future<PaymentRecord> getPaymentByOrderId(String orderId) async {
    if (orderId.trim().isEmpty) {
      throw Exception('Order ID cannot be empty.');
    }

    final requestToken = AuthService().token;

    final uri = Uri.parse('$baseUrl/${Uri.encodeComponent(orderId.trim())}');

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    return PaymentRecord.fromJson(_extractMap(decoded));
  }
}
