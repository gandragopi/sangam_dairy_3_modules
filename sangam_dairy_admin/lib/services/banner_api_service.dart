
import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import 'auth_service.dart';

class BannerModel {
  final String id;
  String title;
  String subtitle;
  String tag;
  String imageUrl;
  bool isActive;

  BannerModel({
    required this.id,
    required this.title,
    required this.subtitle,
    required this.tag,
    required this.imageUrl,
    this.isActive = true,
  });

  factory BannerModel.fromJson(Map<String, dynamic> json) {
    final dynamic activeValue = json['isActive'] ?? json['active'];

    return BannerModel(
      id: json['id']?.toString() ?? '',
      title: json['title']?.toString() ?? '',
      subtitle: json['subtitle']?.toString() ?? '',
      tag: json['tag']?.toString() ?? 'PROMO',
      imageUrl: json['imageUrl']?.toString() ?? '',
      isActive: activeValue is bool
          ? activeValue
          : activeValue?.toString().toLowerCase() != 'false',
    );
  }

  Map<String, dynamic> toJson() => {
    'id': id,
    'title': title,
    'subtitle': subtitle,
    'tag': tag,
    'imageUrl': imageUrl,
    'active': isActive,
  };
}

class BannerApiService {
  static final BannerApiService _instance =
  BannerApiService._internal();

  factory BannerApiService() => _instance;

  BannerApiService._internal();

  String baseUrl = 'http://localhost:8081/api/admin/banners';

  bool isLiveServerConnected = false;

  final List<BannerModel> _mockBanners = [
    BannerModel(
      id: 'BAN-01',
      title: 'Fresh Cow Ghee Festival Offer',
      subtitle: 'Flat ₹50 OFF on all 500ml & 1L Ghee packs',
      tag: 'SPECIAL OFFER',
      imageUrl:
      'https://images.unsplash.com/photo-1628088062854-d1870b4553da?w=600',
      isActive: true,
    ),
    BannerModel(
      id: 'BAN-02',
      title: 'Morning Pure Milk Delivery',
      subtitle: 'Subscribe monthly & get 2 days free delivery',
      tag: 'SUBSCRIPTION',
      imageUrl:
      'https://images.unsplash.com/photo-1550583724-b2692b85b150?w=600',
      isActive: true,
    ),
    BannerModel(
      id: 'BAN-03',
      title: 'Delicious Dairy Sweets & Paneer',
      subtitle: 'Handcrafted fresh paneer & malai peda everyday',
      tag: 'FRESH DAILY',
      imageUrl:
      'https://images.unsplash.com/photo-1587314168485-3236d6710814?w=600',
      isActive: false,
    ),
  ];

  Map<String, String> get _headers {
    final token = AuthService().token;

    if (token == null || token.isEmpty) {
      throw Exception(
        'Authentication token missing. Please login again.',
      );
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
      final response =
      await request().timeout(const Duration(seconds: 10));

      isLiveServerConnected = true;

      AuthService().handleUnauthorizedResponse(
        response,
        requestToken: requestToken,
      );

      if (kDebugMode) {
        debugPrint(
          'Banner API response: ${response.statusCode}',
        );
      }

      return response;
    } catch (e) {
      isLiveServerConnected = false;

      if (kDebugMode) {
        debugPrint('Banner API connection error: $e');
      }

      rethrow;
    }
  }

  // GET /api/admin/banners
  Future<List<BannerModel>> getBanners() async {
    try {
      final requestToken = AuthService().token;

      final response = await _sendRequest(
            () => http.get(
          Uri.parse(baseUrl),
          headers: _headers,
        ),
        requestToken: requestToken,
      );

      if (response.statusCode == 401) {
        throw Exception('Session expired. Please login again.');
      }

      if (response.statusCode == 403) {
        throw Exception(
          'You do not have permission to view banners.',
        );
      }

      if (response.statusCode != 200) {
        throw Exception(
          'Failed to load banners. HTTP ${response.statusCode}: ${response.body}',
        );
      }

      final dynamic decoded = jsonDecode(response.body);

      final List rawList = decoded is List
          ? decoded
          : (decoded is Map ? (decoded['content'] ?? []) : []);

      final apiBanners = rawList
          .map(
            (banner) => BannerModel.fromJson(
          Map<String, dynamic>.from(banner),
        ),
      )
          .toList();

      isLiveServerConnected = true;

      _mockBanners
        ..clear()
        ..addAll(apiBanners);

      return apiBanners;
    } catch (e) {
      if (!AuthService().isAuthenticated) {
        rethrow;
      }

      // Do not use mock data for HTTP or authentication failures.
      // Use mock data only when the server connection is unavailable.
      if (e is TimeoutException ||
          e is http.ClientException ||
          e.toString().contains('SocketException')) {
        if (kDebugMode) {
          debugPrint(
            'Banner API offline ($e). Using mock banners.',
          );
        }

        isLiveServerConnected = false;
        return List.from(_mockBanners);
      }

      rethrow;
    }
  }

  // POST /api/admin/banners
  Future<void> saveBanner(BannerModel banner) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
          () => http.post(
        Uri.parse(baseUrl),
        headers: _headers,
        body: jsonEncode(banner.toJson()),
      ),
      requestToken: requestToken,
    );

    if (response.statusCode == 200 ||
        response.statusCode == 201) {
      if (kDebugMode) {
        debugPrint('POST BANNER SUCCESS: ${response.body}');
      }
      return;
    }

    if (response.statusCode == 401) {
      throw Exception('Session expired. Please login again.');
    }

    if (response.statusCode == 403) {
      throw Exception(
        'You do not have permission to add banners.',
      );
    }

    throw Exception(
      'Banner creation failed. HTTP ${response.statusCode}: ${response.body}',
    );
  }

  // PUT /api/admin/banners/{id}
  Future<void> updateBanner(BannerModel banner) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
          () => http.put(
        Uri.parse(
          '$baseUrl/${Uri.encodeComponent(banner.id)}',
        ),
        headers: _headers,
        body: jsonEncode({
          'title': banner.title,
          'subtitle': banner.subtitle,
          'tag': banner.tag,
          'imageUrl': banner.imageUrl,
          'active': banner.isActive,
        }),
      ),
      requestToken: requestToken,
    );

    if (kDebugMode) {
      debugPrint('PUT BANNER ID: ${banner.id}');
      debugPrint(
        'PUT RESPONSE: ${response.statusCode} - ${response.body}',
      );
    }

    if (response.statusCode == 200) {
      return;
    }

    if (response.statusCode == 401) {
      throw Exception('Session expired. Please login again.');
    }

    if (response.statusCode == 403) {
      throw Exception(
        'You do not have permission to update banners.',
      );
    }

    if (response.statusCode == 404) {
      throw Exception(
        'Banner not found. Please refresh the banner list.',
      );
    }

    if (response.statusCode == 502) {
      throw Exception(
        'Banner update failed: Customer Backend does not support this operation yet (HTTP 502).',
      );
    }

    throw Exception(
      'Banner update failed. HTTP ${response.statusCode}: ${response.body}',
    );
  }

  // DELETE /api/admin/banners/{id}
  Future<void> deleteBanner(String id) async {
    final requestToken = AuthService().token;

    final response = await _sendRequest(
          () => http.delete(
        Uri.parse(
          '$baseUrl/${Uri.encodeComponent(id)}',
        ),
        headers: _headers,
      ),
      requestToken: requestToken,
    );

    if (response.statusCode == 200 ||
        response.statusCode == 204) {
      if (kDebugMode) {
        debugPrint('DELETE BANNER SUCCESS: $id');
      }
      return;
    }

    if (response.statusCode == 401) {
      throw Exception('Session expired. Please login again.');
    }

    if (response.statusCode == 403) {
      throw Exception(
        'You do not have permission to delete banners.',
      );
    }

    if (response.statusCode == 404) {
      throw Exception('Banner not found.');
    }

    throw Exception(
      'Banner deletion failed. HTTP ${response.statusCode}: ${response.body}',
    );
  }
}
