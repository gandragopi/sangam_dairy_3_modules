import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;
import '../core/config/api_config.dart';

class AuthApiService {
  // Backend URL from ApiConfig.
  static String get baseUrl => ApiConfig.baseUrl;

  static const Duration _timeout = Duration(seconds: 60);

  // Register a new customer in the Spring Boot backend.
  static Future<Map<String, dynamic>> registerCustomer({
    required String name,
    required String email,
    required String phone,
    required String password,
  }) async {
    final normalizedName = name.trim();
    final normalizedEmail = email.trim().toLowerCase();
    final normalizedPhone = phone.trim();

    if (normalizedName.isEmpty) {
      throw Exception('Please enter your full name.');
    }
    if (normalizedEmail.isEmpty ||
        !RegExp(r'^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$').hasMatch(normalizedEmail)) {
      throw Exception('Please enter a valid email address.');
    }
    if (!RegExp(r'^[0-9]{10}$').hasMatch(normalizedPhone)) {
      throw Exception('Please enter a valid 10-digit mobile number.');
    }
    if (password.isEmpty) {
      throw Exception('Please enter a password.');
    }

    final uri = Uri.parse('$baseUrl/api/auth/register');

    try {
      final response = await http
          .post(
        uri,
        headers: const {
          'Content-Type': 'application/json',
          'Accept': 'application/json',
        },
        body: jsonEncode({
          'name': normalizedName,
          'email': normalizedEmail,
          'phone': normalizedPhone,
          'password': password,
        }),
      )
          .timeout(_timeout);

      dynamic decoded;
      try {
        decoded = jsonDecode(response.body);
      } catch (_) {
        throw Exception(
          'Invalid response from backend (${response.statusCode}).',
        );
      }

      if (response.statusCode == 200 &&
          decoded is Map<String, dynamic> &&
          decoded['success'] == true) {
        return decoded;
      }

      throw Exception(_message(response));
    } on TimeoutException {
      throw Exception('Registration timed out. Please try again.');
    } on http.ClientException catch (e) {
      throw Exception(
        'Cannot connect to backend. Check your backend URL and connection. '
            'Details: ${e.message}',
      );
    }
  }

  // Log in with mobile number and password (checked by the backend).
  static Future<Map<String, dynamic>> loginWithPassword({
    required String phone,
    required String password,
  }) async {
    final uri = Uri.parse('$baseUrl/api/auth/login-password');

    try {
      final response = await http
          .post(
        uri,
        headers: const {
          'Content-Type': 'application/json',
          'Accept': 'application/json',
        },
        body: jsonEncode({
          'phone': phone.trim(),
          'password': password,
        }),
      )
          .timeout(_timeout);

      dynamic decoded;
      try {
        decoded = jsonDecode(response.body);
      } catch (_) {
        throw Exception(
          'Invalid response from backend (${response.statusCode}).',
        );
      }

      if (response.statusCode == 200 &&
          decoded is Map<String, dynamic> &&
          decoded['success'] == true) {
        return decoded;
      }

      throw Exception(_message(response));
    } on TimeoutException {
      throw Exception('Login timed out. Please try again.');
    } on http.ClientException catch (e) {
      throw Exception(
        'Cannot connect to backend. Check your internet connection. '
            'Details: ${e.message}',
      );
    }
  }

  // Request email OTP.
  static Future<void> requestEmailOtp(String email) async {
    final normalizedEmail = email.trim().toLowerCase();

    if (normalizedEmail.isEmpty ||
        !RegExp(r'^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$')
            .hasMatch(normalizedEmail)) {
      throw Exception('Please enter a valid email address.');
    }

    final uri = Uri.parse('$baseUrl/api/auth/send-otp');

    try {
      final response = await http
          .post(
        uri,
        headers: const {
          'Content-Type': 'application/json',
          'Accept': 'application/json',
        },
        body: jsonEncode({
          'email': normalizedEmail,
        }),
      )
          .timeout(_timeout);

      if (response.statusCode == 200) {
        return;
      }

      throw Exception(_message(response));
    } on TimeoutException {
      throw Exception(
        'OTP request timed out. Please check your internet connection '
            'and backend logs.',
      );
    } on http.ClientException catch (e) {
      throw Exception(
        'Cannot connect to backend. Check your internet connection. '
            'Details: ${e.message}',
      );
    }
  }

  // Verify email OTP.
  static Future<Map<String, dynamic>> verifyEmailOtp({
    required String email,
    required String otp,
  }) async {
    final normalizedEmail = email.trim().toLowerCase();
    final normalizedOtp = otp.trim();

    if (normalizedEmail.isEmpty || normalizedOtp.isEmpty) {
      throw Exception('Enter your email address and OTP.');
    }

    final uri = Uri.parse('$baseUrl/api/auth/verify-otp');

    try {
      final response = await http
          .post(
        uri,
        headers: const {
          'Content-Type': 'application/json',
          'Accept': 'application/json',
        },
        body: jsonEncode({
          'email': normalizedEmail,
          'otp': normalizedOtp,
        }),
      )
          .timeout(_timeout);

      if (response.statusCode == 200) {
        final dynamic decoded = jsonDecode(response.body);

        if (decoded is Map<String, dynamic> &&
            decoded['verified'] == true) {
          return decoded;
        }

        throw Exception(
          'Server did not confirm email verification. '
              'Response: ${response.body}',
        );
      }

      throw Exception(_message(response));
    } on TimeoutException {
      throw Exception(
        'OTP verification timed out. Please try again.',
      );
    } on http.ClientException catch (e) {
      throw Exception(
        'Cannot connect to backend. Check your internet connection. '
            'Details: ${e.message}',
      );
    }
  }

  // Google Sign-In API
  static Future<Map<String, dynamic>> googleLogin({
    required String idToken,
    String? phone,
  }) async {
    if (idToken.trim().isEmpty) {
      throw Exception('Google ID token is missing.');
    }

    final uri = Uri.parse('$baseUrl/api/auth/google');

    try {
      final response = await http
          .post(
        uri,
        headers: const {
          'Content-Type': 'application/json',
          'Accept': 'application/json',
        },
        body: jsonEncode({
          'idToken': idToken,
          if (phone != null) 'phone': phone.trim(),
        }),
      )
          .timeout(_timeout);

      dynamic decoded;

      try {
        decoded = jsonDecode(response.body);
      } catch (_) {
        throw Exception(
          'Invalid backend response (${response.statusCode}).',
        );
      }

      if (response.statusCode == 200 &&
          decoded is Map<String, dynamic> &&
          decoded['success'] == true) {
        return decoded;
      }

      throw Exception(_message(response));
    } on TimeoutException {
      throw Exception('Google login timed out. Please try again.');
    } on http.ClientException catch (e) {
      throw Exception('Cannot connect to backend: ${e.message}');
    }
  }

  // Extract a readable error message from the backend response.
  static String _message(http.Response response) {
    try {
      final dynamic decoded = jsonDecode(response.body);

      if (decoded is Map) {
        final dynamic message =
            decoded['message'] ?? decoded['detail'] ?? decoded['error'];

        if (message != null) {
          return message.toString();
        }
      }
    } catch (_) {
      // Response body is not JSON.
    }

    return 'Request failed (${response.statusCode}). '
        'Server response: ${response.body}';
  }
}
