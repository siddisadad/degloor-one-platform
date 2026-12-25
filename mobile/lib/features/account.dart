// Keep the established Flutter Material API until the separate material package is adopted.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import '../core/api.dart';
import '../core/ui.dart';

Future<List<Json>> cities(MobileApi api) async =>
    records(await api.request('GET', '/cities', auth: false));
Future<List<Json>> addresses(MobileApi api) async =>
    records(await api.request('GET', '/users/me/addresses'));

class AuthPage extends StatefulWidget {
  const AuthPage({super.key, required this.api});
  final MobileApi api;
  @override
  State<AuthPage> createState() => _AuthPageState();
}

class _AuthPageState extends State<AuthPage> {
  final form = GlobalKey<FormState>();
  final email = TextEditingController(),
      password = TextEditingController(),
      name = TextEditingController();
  bool register = false, busy = false, obscure = true;
  String? error;
  @override
  void dispose() {
    email.dispose();
    password.dispose();
    name.dispose();
    super.dispose();
  }

  Future<void> submit() async {
    if (busy || !form.currentState!.validate()) return;
    setState(() {
      busy = true;
      error = null;
    });
    try {
      if (register) {
        await widget.api.register(
          name.text.trim(),
          email.text.trim(),
          password.text,
        );
      }
      await widget.api.signIn(email.text.trim(), password.text);
      password.clear();
      if (mounted) Navigator.pop(context, true);
    } catch (e) {
      if (mounted) setState(() => error = e.toString());
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(tr(context, 'Sign in'))),
    body: Form(
      key: form,
      child: PageBody(
        children: [
          const Icon(Icons.storefront_rounded, size: 58, color: brandGreen),
          heading(
            context,
            register ? 'Create your account' : 'Welcome to DEGLOOR ONE',
            'Discover and connect with your local community.',
          ),
          if (register)
            TextFormField(
              controller: name,
              enabled: !busy,
              maxLength: 100,
              decoration: const InputDecoration(labelText: 'Name'),
              validator: (v) =>
                  v == null || v.trim().isEmpty ? 'Name is required' : null,
            ),
          const SizedBox(height: 12),
          TextFormField(
            controller: email,
            enabled: !busy,
            keyboardType: TextInputType.emailAddress,
            autocorrect: false,
            maxLength: 254,
            decoration: const InputDecoration(
              labelText: 'Email',
              counterText: '',
            ),
            validator: (v) =>
                v == null || !v.contains('@') ? 'Enter an email address' : null,
          ),
          const SizedBox(height: 12),
          TextFormField(
            controller: password,
            enabled: !busy,
            obscureText: obscure,
            maxLength: 72,
            enableSuggestions: false,
            autocorrect: false,
            decoration: InputDecoration(
              labelText: 'Password',
              suffixIcon: IconButton(
                tooltip: obscure ? 'Show password' : 'Hide password',
                onPressed: () => setState(() => obscure = !obscure),
                icon: Icon(
                  obscure
                      ? Icons.visibility_outlined
                      : Icons.visibility_off_outlined,
                ),
              ),
            ),
            validator: (v) =>
                v == null || v.isEmpty || (register && v.length < 12)
                ? (register
                      ? 'Use at least 12 characters'
                      : 'Enter your password')
                : null,
          ),
          if (error != null)
            Text(
              error!,
              style: TextStyle(color: Theme.of(context).colorScheme.error),
            ),
          const SizedBox(height: 12),
          FilledButton(
            onPressed: busy ? null : submit,
            child: Text(
              busy
                  ? 'Please wait…'
                  : register
                  ? 'Create account'
                  : tr(context, 'Sign in'),
            ),
          ),
          TextButton(
            onPressed: busy
                ? null
                : () => setState(() {
                    register = !register;
                    error = null;
                  }),
            child: Text(
              register
                  ? 'Already registered? Sign in'
                  : 'New here? Create an account',
            ),
          ),
          const Text(
            'Your session stays in app memory. You will need to sign in again after restarting the app.',
          ),
        ],
      ),
    ),
  );
}

Future<bool> requireSignIn(BuildContext context, MobileApi api) async {
  if (api.signedIn) return true;
  await openPage<bool>(context, AuthPage(api: api));
  return api.signedIn;
}

Future<void> profileEdit(BuildContext context, MobileApi api) async {
  await openPage(
    context,
    EditForm(
      title: 'Edit profile',
      fields: [
        FieldSpec(
          'displayName',
          'Display name',
          initial: text(api.session!.user, 'displayName'),
          max: 100,
        ),
      ],
      save: (v) async {
        await api.request('PUT', '/users/me', body: v);
        await api.refreshUser();
        return true;
      },
    ),
  );
}

class AddressPage extends StatelessWidget {
  const AddressPage({super.key, required this.api});
  final MobileApi api;
  Future<void> edit(
    BuildContext context,
    VoidCallback reload, [
    Json? row,
  ]) async {
    try {
      final allCities = await cities(api);
      if (!context.mounted) return;
      final data = row ?? {};
      final result = await openPage(
        context,
        EditForm(
          title: row == null ? 'Add address' : 'Edit address',
          fields: [
            FieldSpec(
              'label',
              'Label',
              initial: text(data, 'label', 'Home'),
              max: 50,
            ),
            FieldSpec(
              'recipientName',
              'Recipient name',
              initial: text(data, 'recipientName'),
              max: 100,
            ),
            FieldSpec(
              'phone',
              'Mobile number',
              initial: text(data, 'phone'),
              max: 10,
              keyboard: TextInputType.phone,
              validator: (v) =>
                  RegExp(r'^[0-9]{10}$').hasMatch(v) ? null : 'Use 10 digits',
            ),
            FieldSpec(
              'line1',
              'Street and building',
              initial: text(data, 'line1'),
              max: 150,
            ),
            FieldSpec(
              'line2',
              'Landmark (optional)',
              initial: text(data, 'line2'),
              required: false,
              max: 150,
            ),
            FieldSpec('area', 'Area', initial: text(data, 'area'), max: 100),
            FieldSpec(
              'cityId',
              'City',
              initial: text(
                data,
                'cityId',
                allCities.length == 1 ? text(allCities.first, 'id') : '',
              ),
              options: optionsFor(allCities),
            ),
            FieldSpec(
              'postalCode',
              'PIN code',
              initial: text(data, 'postalCode'),
              max: 6,
              keyboard: TextInputType.number,
              validator: (v) =>
                  RegExp(r'^[0-9]{6}$').hasMatch(v) ? null : 'Use six digits',
            ),
            FieldSpec(
              'isDefault',
              'Default address',
              initial: text(data, 'isDefault', 'false'),
              checkbox: true,
            ),
          ],
          save: (v) => api.request(
            row == null ? 'POST' : 'PUT',
            row == null
                ? '/users/me/addresses'
                : '/users/me/addresses/${text(row, 'id')}',
            body: v,
          ),
        ),
      );
      if (result != null && context.mounted) reload();
    } catch (e) {
      if (context.mounted) message(context, e);
    }
  }

  @override
  Widget build(BuildContext context) => ActionPage<List<Json>>(
    title: 'Saved addresses',
    load: () => addresses(api),
    builder: (context, rows, reload) => PageBody(
      children: [
        FilledButton.icon(
          onPressed: () => edit(context, reload),
          icon: const Icon(Icons.add_location_alt_outlined),
          label: const Text('Add address'),
        ),
        if (rows.isEmpty) const EmptyPanel(label: 'No saved addresses.'),
        for (final row in rows)
          Card(
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    text(row, 'label'),
                    style: Theme.of(context).textTheme.titleMedium,
                  ),
                  if (row['isDefault'] == true) const Text('Default'),
                  Text(
                    '${text(row, 'recipientName')} · ${text(row, 'phone')}\n${text(row, 'line1')}, ${text(row, 'area')} ${text(row, 'postalCode')}',
                  ),
                  Wrap(
                    spacing: 8,
                    children: [
                      TextButton(
                        onPressed: () => edit(context, reload, row),
                        child: const Text('Edit'),
                      ),
                      if (row['isDefault'] != true)
                        TextButton(
                          onPressed: () async {
                            await act(
                              context,
                              () => api.request(
                                'PUT',
                                '/users/me/addresses/${text(row, 'id')}/default',
                              ),
                              reload,
                            );
                          },
                          child: const Text('Make default'),
                        ),
                      TextButton(
                        onPressed: () async {
                          if (await confirm(
                                context,
                                'Remove saved address?',
                                'Past order snapshots will remain unchanged.',
                                action: 'Remove',
                              ) &&
                              context.mounted) {
                            await act(
                              context,
                              () => api.request(
                                'DELETE',
                                '/users/me/addresses/${text(row, 'id')}',
                              ),
                              reload,
                            );
                          }
                        },
                        child: const Text('Remove'),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
      ],
    ),
  );
}

Future<void> act(
  BuildContext context,
  Future<dynamic> Function() operation,
  VoidCallback reload,
) async {
  // A modal barrier prevents rapid duplicate submissions from the same screen.
  if (!context.mounted) return;
  final navigator = Navigator.of(context, rootNavigator: true);
  final route = DialogRoute<void>(
    context: context,
    barrierDismissible: false,
    builder: (_) => const PopScope(
      canPop: false,
      child: Center(child: CircularProgressIndicator()),
    ),
  );
  navigator.push(route);
  Object? error;
  try {
    await operation();
  } catch (e) {
    error = e;
  } finally {
    if (route.isActive) navigator.removeRoute(route);
  }
  if (context.mounted) {
    if (error != null) message(context, error);
    reload();
  }
}

class InboxPage extends StatelessWidget {
  const InboxPage({super.key, required this.api});
  final MobileApi api;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Inbox',
    load: () async => object(
      await api.request('GET', '/notifications', query: {'size': '100'}),
    ),
    builder: (context, data, reload) => PageBody(
      children: [
        heading(context, 'Inbox', '${text(data, 'unreadCount', '0')} unread'),
        OutlinedButton(
          onPressed: () => act(
            context,
            () => api.request('PUT', '/notifications/read-all'),
            reload,
          ),
          child: const Text('Mark all read'),
        ),
        if (records(data['items']).isEmpty)
          const EmptyPanel(label: 'No messages yet.'),
        for (final n in records(data['items']))
          Card(
            child: ListTile(
              leading: Icon(
                n['readAt'] == null
                    ? Icons.mark_email_unread_outlined
                    : Icons.mail_outline,
                color: brandGreen,
              ),
              title: Text(text(n, 'title')),
              subtitle: Text(
                '${text(n, 'message')}\n${localDate(n['createdAt'])}',
              ),
              isThreeLine: true,
              onTap: n['readAt'] == null
                  ? () => act(
                      context,
                      () => api.request(
                        'PUT',
                        '/notifications/${text(n, 'id')}/read',
                      ),
                      reload,
                    )
                  : null,
            ),
          ),
        OutlinedButton(
          onPressed: () async {
            try {
              final pref = object(
                await api.request('GET', '/notifications/preferences'),
              );
              if (!context.mounted) return;
              await openPage(
                context,
                EditForm(
                  title: 'Notification preferences',
                  fields: [
                    FieldSpec(
                      'inAppEnabled',
                      'Receive new in-app messages',
                      initial: text(pref, 'inAppEnabled'),
                      checkbox: true,
                    ),
                  ],
                  save: (v) =>
                      api.request('PUT', '/notifications/preferences', body: v),
                ),
              );
              if (context.mounted) reload();
            } catch (e) {
              if (context.mounted) message(context, e);
            }
          },
          child: const Text('Notification preferences'),
        ),
      ],
    ),
  );
}

Future<void> complaintForm(
  BuildContext context,
  MobileApi api, {
  String? orderId,
  String? serviceId,
}) async {
  final retry = RetryableMutation();
  await openPage(
    context,
    EditForm(
      title: 'Raise support request',
      description:
          'Your request stays private to you and authorized support staff. Do not include passwords or payment credentials.',
      fields: const [
        FieldSpec('subject', 'Subject', max: 100),
        FieldSpec('description', 'Describe the issue', max: 1000, lines: 4),
      ],
      save: (v) => retry.send(api, '/complaints', {
        ...v,
        'orderId': ?orderId,
        'serviceRequestId': ?serviceId,
      }),
    ),
  );
}

class SupportPage extends StatelessWidget {
  const SupportPage({super.key, required this.api});
  final MobileApi api;
  @override
  Widget build(BuildContext context) => PagedPage(
    title: 'Support',
    api: api,
    endpoint: '/complaints',
    actions: [
      IconButton(
        onPressed: () => complaintForm(context, api),
        icon: const Icon(Icons.add),
        tooltip: 'Raise request',
      ),
    ],
    tile: (context, row, reload) => Card(
      child: ListTile(
        title: Text(text(row, 'subject')),
        subtitle: Text(localDate(row['createdAt'])),
        trailing: StatusPill(row['status']),
        onTap: () => openPage(
          context,
          ActionPage<Json>(
            title: 'Support request',
            load: () async => object(
              await api.request('GET', '/complaints/${text(row, 'id')}'),
            ),
            builder: (context, data, _) => PageBody(
              children: [
                heading(context, text(object(data['summary']), 'subject')),
                StatusPill(object(data['summary'])['status']),
                Text(text(data, 'description')),
                for (final h in records(data['history']))
                  ListTile(
                    title: Text(human(h['status'])),
                    subtitle: Text(
                      '${text(h, 'response')}\n${localDate(h['at'])}',
                    ),
                  ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}
