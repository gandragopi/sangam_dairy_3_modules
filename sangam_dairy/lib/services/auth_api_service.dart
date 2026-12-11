
import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import '../core/config/api_config.dart';

class AuthApiService {
// Local backend URL.
static String get baseUrl => ApiConfig.baseUrl;

static const Duration _timeout = Duration(seconds: 60);

static const FlutterSecureStorage _secureStorage =
    FlutterSecureStorage();

static Future<void> loginWithPassword({
  required String identifier,
  required String password,
}) async {
  final value = identifier.trim();

  if (value.isEmpty || password.isEmpty) {
    throw Exception('Phone/email and password are required.');
  }

  final uri = Uri.parse('$baseUrl/api/auth/login-password');

  try {
    final response = await http.post(
      uri,
      headers: const {
        'Content-Type': 'application/json',
        'Accept': 'application/json',
      },
      body: jsonEncode({
        'phone': value,
        'password': password,
      }),
    ).timeout(_timeout);

    final dynamic decoded = jsonDecode(response.body);

    if (response.statusCode == 200 &&
        decoded is Map<String, dynamic> &&
        decoded['success'] == true &&
        decoded['token'] is String &&
        (decoded['token'] as String).isNotEmpty) {

      await _secureStorage.write(
        key: 'customer_jwt_token',
        value: decoded['token'] as String,
      );

      await _secureStorage.write(
        key: 'customer_phone',
        value: decoded['phone']?.toString() ?? value,
      );

      await _secureStorage.write(
        key: 'customer_name',
        value: decoded['name']?.toString() ?? '',
      );

      return;
    }

    throw Exception(
      decoded is Map
          ? decoded['message']?.toString() ?? 'Login failed.'
          : 'Invalid login response.',
    );
  } on TimeoutException {
    throw Exception('Login request timed out. Please try again.');
  } on http.ClientException catch (e) {
    throw Exception('Cannot connect to backend: ${e.message}');
  }
}

static Future<String?> getCustomerToken() async {
  return _secureStorage.read(key: 'customer_jwt_token');
}

static Future<void> clearCustomerToken() async {
  await _secureStorage.delete(key: 'customer_jwt_token');
}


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
      !RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$')
          .hasMatch(normalizedEmail)) {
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
    final response = await http.post(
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
    ).timeout(_timeout);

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
      'Cannot connect to backend. Check your backend URL. '
      'Details: ${e.message}',
    );
  }
}
// Request email OTP
static Future<void> requestEmailOtp(String email) async {
final normalizedEmail = email.trim().toLowerCase();

if (normalizedEmail.isEmpty ||
!RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$')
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

// Verify email OTP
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

// Extract a readable error message from the backend response.
static String _message(http.Response response) {
try {
final dynamic decoded = jsonDecode(response.body);

if (decoded is Map) {
final dynamic message =
decoded['message'] ??
decoded['detail'] ??
decoded['error'];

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
