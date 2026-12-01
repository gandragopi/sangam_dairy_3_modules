import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../models/dashboard_data.dart';
import 'auth_service.dart';

class DashboardApiService {
  static final DashboardApiService _instance = DashboardApiService._internal();

  factory DashboardApiService() => _instance;

  DashboardApiService._internal();

  String baseUrl = 'http://localhost:8081/api/admin/dashboard';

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
        debugPrint('Dashboard API response: ${response.statusCode}');
      }

      return response;
    } catch (e) {
      isLiveServerConnected = false;

      if (kDebugMode) {
        debugPrint('Dashboard API connection error: $e');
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
        message = 'Invalid dashboard request parameters.';
        break;
      case 401:
        message = 'Session expired. Please login again.';
        break;
      case 403:
        message = 'You do not have permission to view dashboard data.';
        break;
      case 502:
      case 503:
        message = 'Main Backend service is unavailable.';
        break;
      default:
        message = 'Dashboard API failed with status ${response.statusCode}.';
    }

    if (response.body.isNotEmpty) {
      message = '$message\n${response.body}';
    }

    throw Exception(message);
  }

  // GET /api/admin/dashboard/summary
  Future<DashboardSummary> getSummary() async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.get(Uri.parse('$baseUrl/summary'), headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    if (decoded is! Map) {
      throw Exception('Invalid dashboard summary response.');
    }

    return DashboardSummary.fromJson(Map<String, dynamic>.from(decoded));
  }

  // GET /api/admin/dashboard/recent-orders?limit=5
  Future<List<DashboardRecentOrder>> getRecentOrders({int limit = 5}) async {
    if (limit < 1 || limit > 50) {
      throw ArgumentError('Recent orders limit must be between 1 and 50.');
    }

    final requestToken = AuthService().token;

    final uri = Uri.parse('$baseUrl/recent-orders')
        .replace(queryParameters: {'limit': limit.toString()});

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    if (decoded is! List) {
      throw Exception('Invalid recent orders response.');
    }

    return decoded
        .map(
          (item) => DashboardRecentOrder.fromJson(
            Map<String, dynamic>.from(item as Map),
          ),
        )
        .toList();
  }

  // GET /api/admin/dashboard/sales-overview?days=30
  Future<SalesOverview> getSalesOverview({int days = 30}) async {
    if (days < 1 || days > 90) {
      throw ArgumentError('Sales overview days must be between 1 and 90.');
    }

    final requestToken = AuthService().token;

    final uri = Uri.parse('$baseUrl/sales-overview')
        .replace(queryParameters: {'days': days.toString()});

    final response = await _sendRequest(
      () => http.get(uri, headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    if (decoded is! Map) {
      throw Exception('Invalid sales overview response.');
    }

    return SalesOverview.fromJson(Map<String, dynamic>.from(decoded));
  }
}
