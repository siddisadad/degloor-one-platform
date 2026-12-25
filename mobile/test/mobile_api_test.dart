import 'dart:async';
import 'dart:convert';
import 'package:degloor_one/core/api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

http.Response response(Object? data, [int status = 200]) => http.Response(
  data == null ? '' : jsonEncode(data),
  status,
  headers: {'content-type': 'application/json'},
);
Json pair(String access, String refresh) => {
  'accessToken': access,
  'refreshToken': refresh,
  'user': {
    'id': 'user-1',
    'displayName': 'Tester',
    'roles': ['CUSTOMER'],
  },
};
const loginEmail = 'tester@example.invalid';

void main() {
  test(
    'relative endpoints, encoding and public requests do not send credentials',
    () async {
      final api = MobileApi(
        base: 'http://localhost:8080/api/v1/',
        client: MockClient((r) async {
          expect(r.url.path, '/api/v1/search');
          expect(r.url.queryParameters['q'], 'a & b');
          expect(r.headers['Authorization'], isNull);
          return response({'businesses': []});
        }),
      );
      addTearDown(api.dispose);
      await api.request('GET', '/search', auth: false, query: {'q': 'a & b'});
      expect(() => api.url('//external.example'), throwsArgumentError);
      expect(
        () => MobileApi(base: 'https://user:pw@example.com'),
        throwsA(isA<ApiException>()),
      );
    },
  );
  test(
    'concurrent 401s coalesce refresh and retry with rotated bearer',
    () async {
      final refresh = Completer<void>();
      int count = 0, old = 0, newAccess = 0;
      final api = MobileApi(
        base: 'http://localhost/api/v1',
        client: MockClient((r) async {
          if (r.url.path.endsWith('/auth/login')) {
            return response(pair('old', 'refresh1'));
          }
          if (r.url.path.endsWith('/auth/refresh')) {
            count++;
            await refresh.future;
            return response(pair('new', 'refresh2'));
          }
          if (r.headers['Authorization'] == 'Bearer old') {
            old++;
            return response({'message': 'Expired'}, 401);
          }
          expect(r.headers['Authorization'], 'Bearer new');
          newAccess++;
          return response({'ok': true});
        }),
      );
      addTearDown(api.dispose);
      await api.signIn(loginEmail, 'test-password');
      final first = api.request('GET', '/users/me'),
          second = api.request('GET', '/cart');
      await Future<void>.delayed(Duration.zero);
      refresh.complete();
      await Future.wait([first, second]);
      expect(count, 1);
      expect(old, 2);
      expect(newAccess, 2);
      expect(api.session!.refresh, 'refresh2');
    },
  );
  test(
    'refresh rejection clears session and prevents further private access',
    () async {
      final api = MobileApi(
        base: 'http://localhost/api/v1',
        client: MockClient((r) async {
          if (r.url.path.endsWith('/auth/login')) {
            return response(pair('expired', 'invalid'));
          }
          return response({'message': 'Session expired'}, 401);
        }),
      );
      addTearDown(api.dispose);
      await api.signIn(loginEmail, 'test-password');
      await expectLater(
        api.request('GET', '/users/me'),
        throwsA(isA<ApiException>()),
      );
      expect(api.signedIn, isFalse);
      await expectLater(
        api.request('GET', '/cart'),
        throwsA(isA<ApiException>()),
      );
    },
  );
  test('late private response is rejected after logout', () async {
    final release = Completer<void>();
    final api = MobileApi(
      base: 'http://localhost/api/v1',
      client: MockClient((r) async {
        if (r.url.path.endsWith('/auth/login')) {
          return response(pair('access', 'refresh'));
        }
        if (r.url.path.endsWith('/auth/logout')) return response(null, 204);
        await release.future;
        return response({'private': 'not for next user'});
      }),
    );
    addTearDown(api.dispose);
    await api.signIn(loginEmail, 'test-password');
    final pending = api.request('GET', '/users/me');
    final verified = expectLater(pending, throwsA(isA<ApiException>()));
    await api.signOut();
    release.complete();
    await verified;
    expect(api.signedIn, isFalse);
  });
  test(
    'uncertain checkout preserves exact key and blocks a second payload',
    () async {
      final body = <Json>[];
      final api = MobileApi(
        base: 'http://localhost/api/v1',
        client: MockClient((r) async {
          if (r.url.path.endsWith('/auth/login')) {
            return response(pair('access', 'refresh'));
          }
          expect(r.url.path.endsWith('/orders'), isTrue);
          body.add(object(jsonDecode(r.body)));
          if (body.length == 1) {
            return response({'message': 'Unavailable'}, 503);
          }
          return response({
            'summary': {'id': 'order-1'},
          }, 201);
        }),
      );
      addTearDown(api.dispose);
      await api.signIn(loginEmail, 'test-password');
      await expectLater(
        api.checkout({'quote': 'q', 'fulfillment': 'PICKUP'}),
        throwsA(isA<ApiException>()),
      );
      expect(api.pendingCheckout, isNotNull);
      await expectLater(
        api.checkout({'quote': 'new', 'fulfillment': 'PICKUP'}),
        throwsA(isA<ApiException>()),
      );
      await api.checkout();
      expect(body.length, 2);
      expect(body.first, body.last);
      expect(api.pendingCheckout, isNull);
    },
  );
  test(
    'definitive quote conflict clears attempt for deliberate re-review',
    () async {
      final api = MobileApi(
        base: 'http://localhost/api/v1',
        client: MockClient((r) async {
          if (r.url.path.endsWith('/auth/login')) {
            return response(pair('access', 'refresh'));
          }
          return response({'message': 'Cart quote changed'}, 409);
        }),
      );
      addTearDown(api.dispose);
      await api.signIn(loginEmail, 'test-password');
      await expectLater(
        api.checkout({'quote': 'old'}),
        throwsA(isA<ApiException>()),
      );
      expect(api.pendingCheckout, isNull);
    },
  );
  test(
    'retryable booking retains exact body after connection failure',
    () async {
      final bodies = <Json>[];
      final api = MobileApi(
        base: 'http://localhost/api/v1',
        client: MockClient((r) async {
          if (r.url.path.endsWith('/auth/login')) {
            return response(pair('access', 'refresh'));
          }
          bodies.add(object(jsonDecode(r.body)));
          return bodies.length == 1
              ? response({'message': 'Unavailable'}, 503)
              : response({'id': 'booking'}, 201);
        }),
      );
      addTearDown(api.dispose);
      await api.signIn(loginEmail, 'test-password');
      final retry = RetryableMutation();
      await expectLater(
        retry.send(api, '/service-requests', {'details': 'repair'}),
        throwsA(isA<ApiException>()),
      );
      await expectLater(
        retry.send(api, '/service-requests', {'details': 'changed'}),
        throwsA(isA<ApiException>()),
      );
      await retry.send(api, '/service-requests', {'details': 'repair'});
      expect(bodies.first, bodies.last);
    },
  );
  test('cash DTOs and seller progression match pickup and delivery', () {
    for (final method in ['CASH_ON_PICKUP', 'CASH_ON_DELIVERY']) {
      expect(isCashPayment(method), isTrue);
      expect(
        ownerNextStates({
          'status': 'PLACED',
          'paymentMethod': method,
          'paymentStatus': 'PENDING',
        }),
        contains('ACCEPTED'),
      );
    }
    expect(isCashPayment('UPI_SANDBOX'), isFalse);
    expect(
      ownerNextStates({
        'status': 'PLACED',
        'paymentMethod': 'UPI_SANDBOX',
        'paymentStatus': 'PENDING',
      }),
      ['CANCELLED'],
    );
    expect(
      ownerNextStates({
        'status': 'PLACED',
        'paymentMethod': 'UPI_SANDBOX',
        'paymentStatus': 'SUCCESS',
      }),
      ['ACCEPTED'],
    );
  });
  test('platform courier rather than seller controls dispatch', () {
    expect(
      ownerNextStates({
        'status': 'READY',
        'deliveryMode': 'PLATFORM_DELIVERY',
        'fulfillment': 'DELIVERY',
        'paymentStatus': 'PENDING',
      }),
      ['CANCELLED'],
    );
    expect(
      ownerNextStates({
        'status': 'READY',
        'deliveryMode': 'PICKUP',
        'fulfillment': 'PICKUP',
        'paymentStatus': 'COLLECTED',
      }),
      contains('COMPLETED'),
    );
  });
  test('missing money is not presented as a real zero amount', () {
    expect(money(null), '—');
    expect(money(0), '₹0.00');
  });
}
