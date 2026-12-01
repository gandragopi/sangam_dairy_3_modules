import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import '../models/product.dart';
import 'auth_service.dart';

class ProductApiService {
  static final ProductApiService _instance = ProductApiService._internal();

  factory ProductApiService() => _instance;

  ProductApiService._internal();

  String baseUrl = 'http://localhost:8081/api/admin/products';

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

  // Send request, track connectivity and handle expired sessions.
  Future<http.Response> _sendRequest(
    Future<http.Response> Function() request, {
    required String? requestToken,
  }) async {
    try {
      final response = await request().timeout(const Duration(seconds: 10));

      isLiveServerConnected = true;

      if (kDebugMode) {
        debugPrint('Product API response: ${response.statusCode}');
      }

      AuthService().handleUnauthorizedResponse(
        response,
        requestToken: requestToken,
      );

      return response;
    } catch (e) {
      isLiveServerConnected = false;

      if (kDebugMode) {
        debugPrint('Product API connection error: $e');
      }

      rethrow;
    }
  }

  // Handle unsuccessful HTTP responses.
  void _checkResponse(http.Response response, List<int> expectedStatuses) {
    if (expectedStatuses.contains(response.statusCode)) {
      return;
    }

    String message;

    switch (response.statusCode) {
      case 400:
        message = 'Invalid product details.';
        break;
      case 401:
        message = 'Session expired. Please login again.';
        break;
      case 403:
        message = 'You do not have permission to manage products.';
        break;
      case 404:
        message = 'Product not found.';
        break;
      case 502:
      case 503:
        message = 'Main Backend service is unavailable.';
        break;
      default:
        message = 'Product API failed with status ${response.statusCode}.';
    }

    if (response.body.isNotEmpty) {
      message = '$message\n${response.body}';
    }

    throw Exception(message);
  }

  // Product payload - backend generates ID during creation.
  Map<String, dynamic> _productPayload(Product product) {
    return {
      'name': product.name,
      'category': product.category,
      'packSize': product.packSize,
      'price': product.price,
      'active': product.active,
      'stockQuantity': product.stockQuantity,
      'description': product.description,
      'imageUrl': product.imageUrl,
    };
  }

  // Extract product list from API response.
  List<dynamic> _extractProductList(dynamic decoded) {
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

      if (decoded['products'] is List) {
        return decoded['products'];
      }
    }

    throw Exception('Invalid products response from backend.');
  }

  // Extract one product from API response.
  Map<String, dynamic> _extractProduct(dynamic decoded) {
    if (decoded is Map<String, dynamic>) {
      if (decoded['data'] is Map) {
        return Map<String, dynamic>.from(decoded['data']);
      }

      if (decoded['product'] is Map) {
        return Map<String, dynamic>.from(decoded['product']);
      }

      return decoded;
    }

    throw Exception('Invalid product response from backend.');
  }

  // 1. GET /api/admin/products
  Future<List<Product>> getProducts() async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.get(Uri.parse(baseUrl), headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);
    final rawProducts = _extractProductList(decoded);

    return rawProducts
        .map<Product>(
          (item) => Product.fromJson(Map<String, dynamic>.from(item)),
        )
        .toList();
  }

  // 2. GET /api/admin/products/{id}
  Future<Product> getProductById(int id) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.get(Uri.parse('$baseUrl/$id'), headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    return Product.fromJson(_extractProduct(decoded));
  }

  // 3. POST /api/admin/products
  Future<Product> addProduct(Product product) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.post(
        Uri.parse(baseUrl),
        headers: _headers,
        body: jsonEncode(_productPayload(product)),
      ),
      requestToken: requestToken,
    );

    _checkResponse(response, [201]);

    final decoded = jsonDecode(response.body);

    return Product.fromJson(_extractProduct(decoded));
  }

  // 4. PUT /api/admin/products/{id}
  Future<Product> updateProduct(Product product) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.put(
        Uri.parse('$baseUrl/${product.id}'),
        headers: _headers,
        body: jsonEncode(_productPayload(product)),
      ),
      requestToken: requestToken,
    );

    _checkResponse(response, [200]);

    final decoded = jsonDecode(response.body);

    return Product.fromJson(_extractProduct(decoded));
  }

  // 5. DELETE /api/admin/products/{id}
  Future<bool> deleteProduct(int id) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
      () => http.delete(Uri.parse('$baseUrl/$id'), headers: _headers),
      requestToken: requestToken,
    );

    _checkResponse(response, [204]);

    return true;
  }
}
