import 'dart:convert';
import 'package:degloor_one/core/api.dart';
import 'package:degloor_one/main.dart';
// Keep the established Flutter Material API until the separate material package is adopted.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  testWidgets(
    'public discovery loads, private cart requires sign-in and locale changes',
    (tester) async {
      final api = MobileApi(
        base: 'http://localhost/api/v1',
        client: MockClient((req) async {
          final path = req.url.path;
          Object data;
          if (path.endsWith('/cities')) {
            data = [
              {'id': 'city', 'name': 'Degloor'},
            ];
          } else if (path.endsWith('/search')) {
            data = {
              'businesses': [
                {
                  'id': 'shop',
                  'name': 'Fixture shop',
                  'category': 'Retail',
                  'area': 'Market',
                },
              ],
              'products': [],
              'services': [],
              'jobs': [],
            };
          } else if (path.endsWith('/platform/notice')) {
            data = {'publicNotice': 'Test notice'};
          } else {
            throw StateError('Unexpected request: $path');
          }
          return http.Response(
            jsonEncode(data),
            200,
            headers: {'content-type': 'application/json'},
          );
        }),
      );
      await tester.pumpWidget(DegloorOne(api: api));
      await tester.pumpAndSettle();
      expect(find.text('Everything local. One app.'), findsOneWidget);
      await tester.scrollUntilVisible(
        find.text('Fixture shop'),
        200,
        scrollable: find.byType(Scrollable).first,
      );
      expect(find.text('Fixture shop'), findsOneWidget);
      await tester.tap(find.text('Cart'));
      await tester.pumpAndSettle();
      expect(find.text('Please sign in first.'), findsOneWidget);
      await tester.tap(find.text('Account'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('English'));
      await tester.pumpAndSettle();
      await tester.tap(find.text('मराठी').last);
      await tester.pumpAndSettle();
      expect(find.text('माझे खाते'), findsOneWidget);
    },
  );
}
