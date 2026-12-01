
import 'dart:convert';
import 'dart:js_interop';

import 'package:http/http.dart' as http;
import 'package:web/web.dart' as web;

import 'auth_service.dart';

class ReportApiService {
  static final ReportApiService _instance =
  ReportApiService._internal();

  factory ReportApiService() => _instance;

  ReportApiService._internal();

  String get baseUrl {
    return AuthService().authApiUrl.replaceFirst(
      RegExp(r'/api/admin/auth/login/?$'),
      '/api/admin/reports',
    );
  }

  Future<void> downloadSalesReport() async {
    await _downloadReport(
      endpoint: 'sales',
      fallbackFilename: 'sangam_orders_report.csv',
    );
  }

  Future<void> downloadInventoryReport() async {
    await _downloadReport(
      endpoint: 'inventory',
      fallbackFilename: 'sangam_products_inventory.csv',
    );
  }

  Future<void> _downloadReport({
    required String endpoint,
    required String fallbackFilename,
  }) async {
    final requestToken = AuthService().token;

    if (requestToken == null || requestToken.isEmpty) {
      throw Exception('Authentication token missing. Please login again.');
    }

    final response = await http.get(
      Uri.parse('$baseUrl/$endpoint'),
      headers: {
        'Accept': 'text/csv',
        'Authorization': 'Bearer $requestToken',
      },
    ).timeout(const Duration(seconds: 30));

    AuthService().handleUnauthorizedResponse(
      response,
      requestToken: requestToken,
    );

    if (response.statusCode == 401) {
      throw Exception('Session expired. Please login again.');
    }

    if (response.statusCode == 403) {
      throw Exception('You do not have permission to download this report.');
    }

    if (response.statusCode != 200) {
      final errorBody = utf8.decode(
        response.bodyBytes,
        allowMalformed: true,
      );

      throw Exception(
        'Report download failed (${response.statusCode}). '
            '${errorBody.isNotEmpty ? errorBody : 'Please try again.'}',
      );
    }

    final contentType =
        response.headers['content-type']?.toLowerCase() ?? '';

    if (!contentType.contains('text/csv')) {
      throw Exception('Server returned an invalid CSV response.');
    }

    final filename = _getFilename(
      response.headers['content-disposition'],
      fallbackFilename,
    );

    _saveCsvInBrowser(response.bodyBytes, filename);
  }

  String _getFilename(
      String? contentDisposition,
      String fallbackFilename,
      ) {
    if (contentDisposition == null) {
      return fallbackFilename;
    }

    final encodedMatch = RegExp(
      r"filename\*\s*=\s*UTF-8''([^;]+)",
      caseSensitive: false,
    ).firstMatch(contentDisposition);

    if (encodedMatch != null) {
      return Uri.decodeComponent(encodedMatch.group(1)!.trim());
    }

    final normalMatch = RegExp(
      r'filename\s*=\s*"([^"]+)"',
      caseSensitive: false,
    ).firstMatch(contentDisposition);

    if (normalMatch != null) {
      return normalMatch.group(1)!;
    }

    return fallbackFilename;
  }

  void _saveCsvInBrowser(
      List<int> bytes,
      String filename,
      ) {
    final csvText = utf8.decode(bytes);

    final blob = web.Blob(
      [csvText.toJS].toJS,
      web.BlobPropertyBag(
        type: 'text/csv;charset=utf-8',
      ),
    );

    final objectUrl = web.URL.createObjectURL(blob);

    final anchor = web.HTMLAnchorElement()
      ..href = objectUrl
      ..download = filename
      ..style.display = 'none';

    web.document.body?.appendChild(anchor);
    anchor.click();
    anchor.remove();

    web.URL.revokeObjectURL(objectUrl);
  }
}
