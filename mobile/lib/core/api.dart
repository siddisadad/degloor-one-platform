import 'dart:async';
import 'dart:convert';
import 'dart:math';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

typedef Json = Map<String, dynamic>;
const configuredApiBase = String.fromEnvironment(
  'API_BASE',
  defaultValue: 'http://10.0.2.2:8080/api/v1',
);

Json object(dynamic value) {
  if (value is Map) return Map<String, dynamic>.from(value);
  throw const ApiException(0, 'Unexpected server response.');
}

List<Json> records(dynamic value) {
  if (value is List) return value.map(object).toList();
  throw const ApiException(0, 'Unexpected server response.');
}

String text(Json row, String key, [String fallback = '']) =>
    row[key]?.toString() ?? fallback;

String money(dynamic value) {
  final amount = value is num ? value : num.tryParse('$value');
  return amount == null || !amount.isFinite
      ? '—'
      : '₹${amount.toStringAsFixed(2)}';
}

String human(dynamic value) => (value ?? '').toString().replaceAll('_', ' ');

// Order and delivery responses use the persisted payment variants, not the
// checkout request's CASH enum. Keep the UI aligned with the server DTO.
bool isCashPayment(dynamic method) =>
    method == 'CASH_ON_PICKUP' || method == 'CASH_ON_DELIVERY';

List<String> ownerNextStates(Json o) {
  final platform = o['deliveryMode'] == 'PLATFORM_DELIVERY';
  switch (o['status']) {
    case 'PLACED':
      return [
        if (isCashPayment(o['paymentMethod']) ||
            o['paymentStatus'] == 'SUCCESS')
          'ACCEPTED',
        if (o['paymentStatus'] != 'SUCCESS') 'CANCELLED',
      ];
    case 'ACCEPTED':
      return ['PREPARING', if (o['paymentStatus'] != 'SUCCESS') 'CANCELLED'];
    case 'PREPARING':
      return ['READY', if (o['paymentStatus'] != 'SUCCESS') 'CANCELLED'];
    case 'READY':
      return [
        if (!platform)
          (o['fulfillment'] == 'PICKUP' ? 'COMPLETED' : 'OUT_FOR_DELIVERY'),
        if (o['paymentStatus'] != 'SUCCESS') 'CANCELLED',
      ];
    case 'OUT_FOR_DELIVERY':
      return [if (!platform) 'COMPLETED'];
    default:
      return [];
  }
}

String newRequestId() {
  final random = Random.secure();
  final bytes = List<int>.generate(16, (_) => random.nextInt(256));
  bytes[6] = (bytes[6] & 15) | 64;
  bytes[8] = (bytes[8] & 63) | 128;
  final h = bytes.map((x) => x.toRadixString(16).padLeft(2, '0')).join();
  return '${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}';
}

class ApiException implements Exception {
  const ApiException(this.status, this.message, {this.fields = const {}});
  final int status;
  final String message;
  final Json fields;
  bool get uncertain => status == 0 || status >= 500 || status == 429;
  @override
  String toString() =>
      fields.isEmpty ? message : '$message ${fields.values.join(' ')}';
}

class Session {
  Session.fromJson(Json value)
    : access = _token(value['accessToken']),
      refresh = _token(value['refreshToken']),
      user = object(value['user']);
  static String _token(dynamic value) {
    if (value is! String || value.isEmpty) {
      throw const ApiException(0, 'Unexpected server session response.');
    }
    return value;
  }

  final String access;
  final String refresh;
  final Json user;
}

class CheckoutAttempt {
  CheckoutAttempt(Json payload)
    : body = Map.unmodifiable({...payload, 'idempotencyKey': newRequestId()});
  final Json body;
}

/// A single app-scoped client. Credentials and unfinished checkout payloads are
/// held only in RAM. The server remains the authority on prices and permissions.
class MobileApi extends ChangeNotifier {
  MobileApi({String base = configuredApiBase, http.Client? client})
    : base = _validateBase(base),
      _client = client ?? http.Client();

  final Uri base;
  final http.Client _client;
  Session? _session;
  Future<void>? _refreshInFlight;
  int _generation = 0;
  bool _disposed = false;
  CheckoutAttempt? pendingCheckout;
  bool _checkoutBusy = false;

  Session? get session => _session;
  bool get signedIn => _session != null;
  int get generation => _generation;

  static Uri _validateBase(String value) {
    final uri = Uri.tryParse(value);
    if (uri == null ||
        !uri.hasAuthority ||
        uri.host.isEmpty ||
        uri.userInfo.isNotEmpty ||
        uri.hasQuery ||
        uri.hasFragment ||
        !['http', 'https'].contains(uri.scheme) ||
        (kReleaseMode && uri.scheme != 'https')) {
      throw const ApiException(
        0,
        'Set a valid HTTPS API_BASE for release builds.',
      );
    }
    return uri.replace(path: uri.path.replaceFirst(RegExp(r'/+$'), ''));
  }

  Uri url(String path, [Map<String, String>? query]) {
    if (!path.startsWith('/') ||
        path.startsWith('//') ||
        path.contains('?') ||
        path.contains('#')) {
      throw ArgumentError('Use a relative API endpoint path.');
    }
    return base.replace(path: '${base.path}$path', queryParameters: query);
  }

  Future<dynamic> _send(
    String method,
    String path, {
    Json? body,
    String? access,
    Map<String, String>? query,
  }) async {
    final request = http.Request(method, url(path, query))
      ..followRedirects = false
      ..headers['Accept'] = 'application/json';
    if (access != null) request.headers['Authorization'] = 'Bearer $access';
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.body = jsonEncode(body);
    }
    http.Response response;
    try {
      response = await http.Response.fromStream(
        await _client.send(request).timeout(const Duration(seconds: 20)),
      ).timeout(const Duration(seconds: 20));
    } on TimeoutException {
      throw const ApiException(
        0,
        'Request timed out. Check the connection before retrying.',
      );
    } on http.ClientException {
      throw const ApiException(
        0,
        'Unable to reach the API. Check your connection.',
      );
    }
    dynamic decoded;
    try {
      if (response.bodyBytes.isNotEmpty) {
        decoded = jsonDecode(utf8.decode(response.bodyBytes));
      }
    } on FormatException {
      if (response.statusCode >= 200 && response.statusCode < 300) {
        throw const ApiException(0, 'Unexpected server response.');
      }
    }
    if (response.statusCode < 200 || response.statusCode >= 300) {
      final error = decoded is Map ? object(decoded) : <String, dynamic>{};
      throw ApiException(
        response.statusCode,
        text(error, 'message', 'Request failed (${response.statusCode}).'),
        fields: error['fieldErrors'] is Map ? object(error['fieldErrors']) : {},
      );
    }
    return decoded;
  }

  Future<dynamic> request(
    String method,
    String path, {
    Json? body,
    bool auth = true,
    Map<String, String>? query,
  }) async {
    if (!auth) return _send(method, path, body: body, query: query);
    final before = _session;
    if (before == null) throw const ApiException(401, 'Please sign in first.');
    final epoch = generation;
    try {
      final value = await _send(
        method,
        path,
        body: body,
        query: query,
        access: before.access,
      );
      _requireGeneration(epoch);
      return value;
    } on ApiException catch (error) {
      if (error.status != 401 || epoch != generation || _session == null) {
        rethrow;
      }
      // A concurrent request may already have rotated this access token.
      if (_session!.access == before.access) await _refresh(epoch);
      _requireGeneration(epoch);
      try {
        final result = await _send(
          method,
          path,
          body: body,
          query: query,
          access: _session!.access,
        );
        _requireGeneration(epoch);
        return result;
      } on ApiException catch (retry) {
        if (retry.status == 401 && epoch == generation) _clear();
        rethrow;
      }
    }
  }

  void _requireGeneration(int epoch) {
    if (epoch != generation || _session == null || _disposed) {
      throw const ApiException(401, 'Session changed. Please sign in again.');
    }
  }

  Future<void> _refresh(int epoch) async {
    if (_refreshInFlight != null) return _refreshInFlight!;
    final previous = _session!;
    final work = () async {
      try {
        final pair = Session.fromJson(
          object(
            await _send(
              'POST',
              '/auth/refresh',
              body: {'refreshToken': previous.refresh},
            ),
          ),
        );
        if (epoch != generation || _disposed || _session == null) {
          // Sign-out won the race; do not retain a newly rotated session.
          try {
            await _send('POST', '/auth/logout', access: pair.access);
          } catch (_) {}
          throw const ApiException(401, 'Session changed.');
        }
        _session = pair;
        notifyListeners();
      } on ApiException catch (error) {
        if ((error.status == 401 || error.status == 403) &&
            epoch == generation) {
          _clear();
        }
        rethrow;
      }
    }();
    _refreshInFlight = work;
    try {
      await work;
    } finally {
      if (identical(_refreshInFlight, work)) _refreshInFlight = null;
    }
  }

  Future<void> register(String name, String email, String password) async {
    await _send(
      'POST',
      '/auth/register',
      body: {'displayName': name, 'email': email, 'password': password},
    );
  }

  Future<void> signIn(String email, String password) async {
    final epoch = generation;
    final pair = Session.fromJson(
      object(
        await _send(
          'POST',
          '/auth/login',
          body: {'email': email, 'password': password},
        ),
      ),
    );
    if (epoch != generation || _disposed) {
      try {
        await _send('POST', '/auth/logout', access: pair.access);
      } catch (_) {}
      throw const ApiException(401, 'Sign-in was superseded.');
    }
    _generation++;
    _refreshInFlight = null;
    _session = pair;
    pendingCheckout = null;
    _checkoutBusy = false;
    notifyListeners();
  }

  Future<void> signOut() async {
    final old = _session;
    _clear();
    if (old != null) {
      // Local credentials are removed even if the network is unavailable.
      try {
        await _send('POST', '/auth/logout', access: old.access);
      } catch (_) {}
    }
  }

  void _clear() {
    _generation++;
    _session = null;
    _refreshInFlight = null;
    pendingCheckout = null;
    _checkoutBusy = false;
    if (!_disposed) notifyListeners();
  }

  Future<void> refreshUser() async {
    final epoch = generation;
    final user = object(await request('GET', '/users/me'));
    _requireGeneration(epoch);
    final pair = _session!;
    _session = Session.fromJson({
      'accessToken': pair.access,
      'refreshToken': pair.refresh,
      'user': user,
    });
    notifyListeners();
  }

  Future<Json> addToCart(String productId) async {
    if (pendingCheckout != null) {
      throw const ApiException(
        409,
        'Recover the previous checkout from your cart first.',
      );
    }
    return object(
      await request(
        'POST',
        '/cart/items',
        body: {'productId': productId, 'quantity': 1},
      ),
    );
  }

  Future<Json> checkout([Json? payload]) async {
    if (!signedIn) throw const ApiException(401, 'Please sign in first.');
    if (_checkoutBusy) {
      throw const ApiException(409, 'Checkout already in progress.');
    }
    if (payload != null && pendingCheckout != null) {
      throw const ApiException(409, 'Recover the previous checkout first.');
    }
    if (payload != null) pendingCheckout = CheckoutAttempt(payload);
    final attempt = pendingCheckout;
    if (attempt == null) {
      throw const ApiException(400, 'Review your cart first.');
    }
    final epoch = generation;
    _checkoutBusy = true;
    try {
      final order = object(
        await request('POST', '/orders', body: attempt.body),
      );
      if (epoch == generation) pendingCheckout = null;
      return order;
    } on ApiException catch (error) {
      if (epoch == generation && !error.uncertain) pendingCheckout = null;
      rethrow;
    } finally {
      if (epoch == generation) _checkoutBusy = false;
    }
  }

  @override
  void dispose() {
    _disposed = true;
    _generation++;
    _session = null;
    pendingCheckout = null;
    _client.close();
    super.dispose();
  }
}

/// Retains a request ID for an uncertain outcome. Form edits are blocked until
/// the exact previous payload is recovered; a different request is never sent
/// under a new key merely because the network failed.
class RetryableMutation {
  CheckoutAttempt? _attempt;
  bool _busy = false;
  Future<dynamic> send(MobileApi api, String path, Json payload) async {
    if (_busy) throw const ApiException(409, 'Request already in progress.');
    final prior = _attempt;
    if (prior != null &&
        jsonEncode({...prior.body}..remove('idempotencyKey')) !=
            jsonEncode(payload)) {
      throw const ApiException(
        409,
        'The previous outcome is uncertain. Restore the same form values and retry, or check your request history before leaving.',
      );
    }
    _attempt ??= CheckoutAttempt(payload);
    _busy = true;
    try {
      final value = await api.request('POST', path, body: _attempt!.body);
      _attempt = null;
      return value;
    } on ApiException catch (e) {
      if (!e.uncertain) _attempt = null;
      rethrow;
    } finally {
      _busy = false;
    }
  }
}
