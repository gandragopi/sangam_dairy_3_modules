import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../models/customer.dart';
import '../models/order.dart';
import 'auth_service.dart';

class CustomerApiService {
  static final CustomerApiService _instance = CustomerApiService._internal();

  factory CustomerApiService() => _instance;

  CustomerApiService._internal();

  String baseUrl = 'http://localhost:8081/api/admin/customers';

  bool isLiveServerConnected = false;

  Map<String, String> _headers(String? requestToken) {
    if (requestToken == null || requestToken.isEmpty) {
      throw Exception('Authentication token missing. Please login again.');
    }

    return {
      'Accept': 'application/json',
      'Content-Type': 'application/json',
      'Authorization': 'Bearer $requestToken',
    };
  }

  Future<http.Response> _sendRequest(
    Future<http.Response> Function() request, {
    required String? requestToken,
  }) async {
    try {
      final response = await request().timeout(const Duration(seconds: 15));

      isLiveServerConnected = true;

      AuthService().handleUnauthorizedResponse(
        response,
        requestToken: requestToken,
      );

      if (kDebugMode) {
        debugPrint('Customer API response: ${response.statusCode}');
      }

      return response;
    } catch (e) {
      isLiveServerConnected = false;

      if (kDebugMode) {
        debugPrint('Customer API connection error: $e');
      }

      rethrow;
    }
  }

  void _checkResponse(http.Response response, {required String resource}) {
    if (response.statusCode == 200) return;

    String message;

    switch (response.statusCode) {
      case 400:
        message = 'Invalid customer request.';
        break;
      case 401:
        message = 'Session expired. Please login again.';
        break;
      case 403:
        message = 'You do not have permission to view customers.';
        break;
      case 404:
        message = '$resource not found.';
        break;
      case 409:
        message = 'Customer phone number is invalid.';
        break;
      case 502:
        message = 'Main Backend service failed.';
        break;
      case 503:
        message = 'Main Backend service is unavailable.';
        break;
      default:
        message =
            '$resource request failed with status ${response.statusCode}.';
    }

    throw Exception(message);
  }

  List<dynamic> _extractList(dynamic decoded, String resource) {
    if (decoded is List) {
      return decoded;
    }

    throw Exception('Invalid $resource response from backend.');
  }

  Map<String, dynamic> _extractObject(dynamic decoded, String resource) {
    if (decoded is Map<String, dynamic>) {
      return decoded;
    }

    throw Exception('Invalid $resource response from backend.');
  }

  // GET /api/admin/customers
  Future<List<Customer>> getCustomers() async {
    final requestToken = AuthService().token;
    final uri = Uri.parse(baseUrl);

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers(requestToken)),
      requestToken: requestToken,
    );

    _checkResponse(response, resource: 'Customer list');

    final dynamic decoded = jsonDecode(response.body);
    final rawCustomers = _extractList(decoded, 'customer list');

    return rawCustomers.map<Customer>((item) {
      if (item is! Map) {
        throw Exception('Invalid customer item received from backend.');
      }

      return Customer.fromJson(Map<String, dynamic>.from(item));
    }).toList();
  }

  // GET /api/admin/customers/{id}
  Future<Customer> getCustomerById(String id) async {
    final requestToken = AuthService().token;

    final uri = Uri.parse('$baseUrl/${Uri.encodeComponent(id)}');

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers(requestToken)),
      requestToken: requestToken,
    );

    _checkResponse(response, resource: 'Customer');

    final dynamic decoded = jsonDecode(response.body);
    final customerJson = _extractObject(decoded, 'customer');

    return Customer.fromJson(customerJson);
  }

  // GET /api/admin/customers/{id}/orders
  Future<List<Order>> getCustomerOrders(String customerId) async {
    final requestToken = AuthService().token;

    final uri = Uri.parse('$baseUrl/${Uri.encodeComponent(customerId)}/orders');

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers(requestToken)),
      requestToken: requestToken,
    );

    _checkResponse(response, resource: 'Customer orders');

    final dynamic decoded = jsonDecode(response.body);
    final rawOrders = _extractList(decoded, 'customer orders');

    return rawOrders.map<Order>((item) {
      if (item is! Map) {
        throw Exception('Invalid customer order received from backend.');
      }

      return Order.fromJson(Map<String, dynamic>.from(item));
    }).toList();
  }
}
