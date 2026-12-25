import 'package:degloor_one/core/api.dart';
import 'package:flutter_test/flutter_test.dart';

const enabled = bool.fromEnvironment('LIVE_API', defaultValue: false);
const address = String.fromEnvironment(
  'LIVE_API_BASE',
  defaultValue: 'http://127.0.0.1:8080/api/v1',
);
const adminEmail = String.fromEnvironment('LIVE_ADMIN_EMAIL');
const adminPassword = String.fromEnvironment('LIVE_ADMIN_PASSWORD');

void main() {
  test(
    'live API: register, verification, catalogue, order, owner progression and review',
    () async {
      // CI only: creates disposable synthetic records. Never target production.
      expect(Uri.parse(address).host, anyOf('127.0.0.1', 'localhost'));
      expect(adminEmail, isNotEmpty);
      expect(adminPassword, isNotEmpty);
      final customer = MobileApi(base: address),
          owner = MobileApi(base: address),
          admin = MobileApi(base: address);
      addTearDown(() async {
        for (final a in [customer, owner, admin]) {
          await a.signOut();
          a.dispose();
        }
      });
      final suffix = newRequestId().substring(0, 8);
      const password = 'local-fixture-password-9';
      final city = records(
        await customer.request('GET', '/cities', auth: false),
      ).first;
      await customer.register(
        'Mobile customer',
        'mobile-c-$suffix@example.invalid',
        password,
      );
      await customer.signIn('mobile-c-$suffix@example.invalid', password);
      await owner.register(
        'Mobile owner',
        'mobile-o-$suffix@example.invalid',
        password,
      );
      await owner.signIn('mobile-o-$suffix@example.invalid', password);
      await admin.signIn(adminEmail, adminPassword);
      final business = object(
        await owner.request(
          'POST',
          '/businesses',
          body: {
            'name': 'Mobile shop $suffix',
            'category': 'Retail',
            'cityId': city['id'],
            'area': 'Fixture area',
            'address': 'Fixture public address',
            'description': 'Synthetic test',
          },
        ),
      );
      final bid = text(business, 'id');
      await admin.request(
        'POST',
        '/admin/businesses/$bid/verification',
        body: {'decision': 'APPROVED', 'note': 'Synthetic local test'},
      );
      await owner.refreshUser();
      final product = object(
        await owner.request(
          'POST',
          '/businesses/$bid/products',
          body: {
            'name': 'Mobile item $suffix',
            'category': 'Retail',
            'price': 45,
            'inStock': true,
            'published': true,
            'stockQuantity': 2,
          },
        ),
      );
      final found = object(
        await customer.request(
          'GET',
          '/search',
          auth: false,
          query: {'q': suffix, 'cityId': text(city, 'id')},
        ),
      );
      expect(
        records(found['products']).any((p) => p['id'] == product['id']),
        isTrue,
      );
      final saved = object(
        await customer.request(
          'POST',
          '/users/me/addresses',
          body: {
            'label': 'Fixture',
            'recipientName': 'Mobile customer',
            'phone': '9000000000',
            'line1': 'Synthetic address',
            'line2': '',
            'area': 'Fixture area',
            'cityId': city['id'],
            'postalCode': '431717',
            'isDefault': true,
          },
        ),
      );
      expect(saved['isDefault'], isTrue);
      final cart = await customer.addToCart(text(product, 'id'));
      expect(cart['checkoutReady'], isTrue);
      final order = await customer.checkout({
        'quote': cart['quote'],
        'fulfillment': 'PICKUP',
        'addressId': null,
        'deliveryMode': 'PICKUP',
        'paymentMethod': 'CASH',
      });
      final summary = object(order['summary']);
      final oid = text(summary, 'id');
      expect(summary['total'], 45);
      expect(summary['paymentMethod'], 'CASH_ON_PICKUP');
      final orders = records(await customer.request('GET', '/orders'));
      expect(orders.any((o) => o['id'] == oid), isTrue);
      await expectLater(
        owner.request('GET', '/orders/$oid'),
        throwsA(isA<ApiException>().having((e) => e.status, 'status', 404)),
      );
      for (final state in ['ACCEPTED', 'PREPARING', 'READY', 'COMPLETED']) {
        final current = object(
          await owner.request('GET', '/businesses/$bid/orders/$oid'),
        );
        final view = object(current['summary']);
        expect(ownerNextStates(view), contains(state));
        await owner.request(
          'POST',
          '/businesses/$bid/orders/$oid/status',
          body: {
            'status': state,
            'cashCollected':
                state == 'COMPLETED' && isCashPayment(view['paymentMethod']),
          },
        );
      }
      final complete = object(await customer.request('GET', '/orders/$oid'));
      expect(object(complete['summary'])['status'], 'COMPLETED');
      expect(object(complete['summary'])['paymentStatus'], 'COLLECTED');
      await customer.request(
        'POST',
        '/reviews',
        body: {
          'orderId': oid,
          'rating': 5,
          'comment': 'Synthetic mobile integration test',
        },
      );
      final inbox = object(await customer.request('GET', '/notifications'));
      expect(records(inbox['items']), isNotEmpty);
      await customer.request('PUT', '/notifications/read-all');
      expect(
        object(await customer.request('GET', '/notifications'))['unreadCount'],
        0,
      );
    },
    skip: !enabled,
    timeout: const Timeout(Duration(minutes: 3)),
  );
}
