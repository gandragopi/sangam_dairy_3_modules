import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

class AdminUser {
  final String id;
  final String name;
  final String email;
  final String role;
  final String token;
  final String avatarUrl;

  AdminUser({
    required this.id,
    required this.name,
    required this.email,
    required this.role,
    this.token = '',
    this.avatarUrl = '',
  });

  factory AdminUser.fromJson(Map<String, dynamic> json, {String token = ''}) {
    return AdminUser(
      id: json['id']?.toString() ?? '',
      name: json['name']?.toString() ?? '',
      email: json['email']?.toString() ?? '',
      role: json['role']?.toString() ?? '',
      token: token,
      avatarUrl: json['avatarUrl']?.toString() ?? '',
    );
  }

  Map<String, dynamic> toJson() {
    return {
      'id': id,
      'name': name,
      'email': email,
      'role': role,
      'token': token,
      'avatarUrl': avatarUrl,
    };
  }
}

class AuthResult {
  final bool success;
  final String message;
  final AdminUser? user;

  AuthResult({required this.success, this.message = '', this.user});
}

class AuthService extends ChangeNotifier {
  static final AuthService _instance = AuthService._internal();

  factory AuthService() => _instance;

  AuthService._internal();

  AdminUser? _currentUser;
  String? _token;

  String authApiUrl = 'http://localhost:8081/api/admin/auth/login';

  String get profileApiUrl {
    return authApiUrl.replaceFirst(RegExp(r'/login/?$'), '/me');
  }

  bool get isAuthenticated =>
      _currentUser != null && _token != null && _token!.isNotEmpty;

  AdminUser? get currentUser => _currentUser;

  String? get token => _token;

  /// Clears the current session.
  /// The optional token prevents an old request from logging out
  /// a newer session.
  void handleUnauthorized({String? requestToken}) {
    if (_token == null && _currentUser == null) {
      return;
    }

    if (requestToken != null && requestToken != _token) {
      return;
    }

    if (kDebugMode) {
      debugPrint('Authentication expired. Clearing admin session.');
    }

    _token = null;
    _currentUser = null;

    notifyListeners();
  }

  /// Call this only for protected API responses.
  /// Do not use it for the login endpoint.
  void handleUnauthorizedResponse(
    http.Response response, {
    String? requestToken,
  }) {
    if (response.statusCode == 401) {
      handleUnauthorized(requestToken: requestToken);
    }
  }

  Future<AuthResult> login({
    required String email,
    required String password,
    bool tryBackendServerFirst = true,
  }) async {
    final cleanEmail = email.trim().toLowerCase();

    if (cleanEmail.isEmpty || password.isEmpty) {
      return AuthResult(
        success: false,
        message: 'Please enter email and password.',
      );
    }

    try {
      final response = await http
          .post(
            Uri.parse(authApiUrl),
            headers: {
              'Content-Type': 'application/json',
              'Accept': 'application/json',
            },
            body: jsonEncode({'email': cleanEmail, 'password': password}),
          )
          .timeout(const Duration(seconds: 15));

      if (response.statusCode == 200) {
        final dynamic decoded = jsonDecode(response.body);

        if (decoded is! Map<String, dynamic>) {
          return AuthResult(
            success: false,
            message: 'Invalid login response from server.',
          );
        }

        final receivedToken = decoded['token']?.toString() ?? '';
        final userData = decoded['user'];

        if (decoded['success'] != true ||
            receivedToken.isEmpty ||
            userData is! Map<String, dynamic>) {
          return AuthResult(
            success: false,
            message: 'Login response is missing token or user details.',
          );
        }

        _token = receivedToken;

        final profileResult = await getProfile();

        if (!profileResult.success) {
          handleUnauthorized(requestToken: receivedToken);

          return AuthResult(success: false, message: profileResult.message);
        }

        return AuthResult(
          success: true,
          message: decoded['message']?.toString() ?? 'Login successful.',
          user: _currentUser,
        );
      }

      if (response.statusCode == 401 || response.statusCode == 403) {
        return AuthResult(
          success: false,
          message: 'Invalid email or password.',
        );
      }

      return AuthResult(
        success: false,
        message: 'Login failed. Server returned ${response.statusCode}.',
      );
    } catch (e) {
      if (kDebugMode) {
        debugPrint('Admin login error: $e');
      }

      return AuthResult(
        success: false,
        message: 'Unable to connect to backend. Check server and browser network settings.',
      );
    }
  }

  Future<AuthResult> getProfile() async {
    final requestToken = _token;

    if (requestToken == null || requestToken.isEmpty) {
      return AuthResult(
        success: false,
        message: 'Authentication token is missing.',
      );
    }

    try {
      final response = await http
          .get(
            Uri.parse(profileApiUrl),
            headers: {
              'Accept': 'application/json',
              'Authorization': 'Bearer $requestToken',
            },
          )
          .timeout(const Duration(seconds: 15));

      if (response.statusCode == 200) {
        // Ignore responses belonging to an older session.
        if (_token != requestToken) {
          return AuthResult(
            success: false,
            message: 'Authentication session changed. Please login again.',
          );
        }

        final dynamic decoded = jsonDecode(response.body);

        if (decoded is! Map<String, dynamic>) {
          return AuthResult(
            success: false,
            message: 'Invalid profile response.',
          );
        }

        _currentUser = AdminUser.fromJson(decoded, token: requestToken);

        notifyListeners();

        return AuthResult(
          success: true,
          message: 'Profile loaded successfully.',
          user: _currentUser,
        );
      }

      if (response.statusCode == 401) {
        handleUnauthorized(requestToken: requestToken);

        return AuthResult(
          success: false,
          message: 'Session expired. Please login again.',
        );
      }

      return AuthResult(
        success: false,
        message: 'Unable to load profile. Status: ${response.statusCode}.',
      );
    } catch (e) {
      if (kDebugMode) {
        debugPrint('Admin profile error: $e');
      }

      return AuthResult(
        success: false,
        message: 'Unable to connect to profile API.',
      );
    }
  }

  void logout() {
    handleUnauthorized();
  }
}
