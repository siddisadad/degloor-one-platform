// Keep the established Flutter Material API until the separate material package is adopted.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import '../core/api.dart';
import '../core/ui.dart';
import 'account.dart';
import 'commerce.dart';

Future<Json?> optionalProfile(MobileApi api, String endpoint) async {
  try {
    return object(await api.request('GET', endpoint));
  } on ApiException catch (e) {
    if (e.status == 404) return null;
    rethrow;
  }
}

class ProviderPage extends StatelessWidget {
  const ProviderPage({super.key, required this.api, required this.id});
  final MobileApi api;
  final String id;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Service provider',
    load: () async => object(
      await api.request('GET', '/services/providers/$id', auth: false),
    ),
    builder: (context, p, reload) => PageBody(
      children: [
        heading(
          context,
          text(p, 'name'),
          '${text(p, 'area')} · ${text(p, 'cityName')}',
        ),
        Text(text(p, 'description')),
        Text(
          '${p['available'] == true ? 'Available for requests' : 'Unavailable'} · ★ ${text(p, 'averageRating', '0')}',
        ),
        Wrap(
          spacing: 6,
          children: [
            for (final c in records(p['categories']))
              Chip(label: Text(text(c, 'name'))),
          ],
        ),
        FilledButton(
          onPressed: p['available'] == true
              ? () async {
                  if (!await requireSignIn(context, api) || !context.mounted) {
                    return;
                  }
                  await openPage(context, BookingForm(api: api, provider: p));
                }
              : null,
          child: const Text('Request service'),
        ),
        LinkTile(
          icon: Icons.star_outline,
          label: 'Reviews',
          onTap: () => openPage(
            context,
            ReviewsPage(api: api, endpoint: '/services/providers/$id/reviews'),
          ),
        ),
      ],
    ),
  );
}

class BookingForm extends StatefulWidget {
  const BookingForm({super.key, required this.api, required this.provider});
  final MobileApi api;
  final Json provider;
  @override
  State<BookingForm> createState() => _BookingFormState();
}

class _BookingFormState extends State<BookingForm> {
  final detail = TextEditingController();
  final retry = RetryableMutation();
  late Future<List<Json>> future;
  String? category, address;
  DateTime? start;
  int minutes = 60;
  bool busy = false;
  String? error;
  @override
  void initState() {
    super.initState();
    future = addresses(widget.api);
  }

  @override
  void dispose() {
    detail.dispose();
    super.dispose();
  }

  Future<void> chooseDate() async {
    final now = DateTime.now();
    final date = await showDatePicker(
      context: context,
      firstDate: now,
      lastDate: now.add(const Duration(days: 90)),
      initialDate: start ?? now,
    );
    if (date == null || !mounted) return;
    final time = await showTimePicker(
      context: context,
      initialTime: TimeOfDay.fromDateTime(
        start ?? now.add(const Duration(hours: 1)),
      ),
    );
    if (time != null && mounted) {
      setState(
        () => start = DateTime(
          date.year,
          date.month,
          date.day,
          time.hour,
          time.minute,
        ),
      );
    }
  }

  Future<void> submit() async {
    if (busy) return;
    if (category == null ||
        address == null ||
        start == null ||
        detail.text.trim().isEmpty) {
      setState(
        () => error =
            'Select category, address, date/time and describe the work.',
      );
      return;
    }
    setState(() {
      busy = true;
      error = null;
    });
    try {
      await retry.send(widget.api, '/service-requests', {
        'providerId': widget.provider['id'],
        'categoryId': category,
        'addressId': address,
        'details': detail.text.trim(),
        'scheduledStart': start!.toUtc().toIso8601String(),
        'durationMinutes': minutes,
      });
      if (mounted) Navigator.pop(context, true);
    } catch (e) {
      if (mounted) setState(() => error = e.toString());
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Request service')),
    body: FutureBuilder<List<Json>>(
      future: future,
      builder: (context, s) {
        if (s.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (s.hasError) {
          return ErrorPanel(
            s.error!,
            () => setState(() => future = addresses(widget.api)),
          );
        }
        final own = s.data!
            .where((a) => a['cityId'] == widget.provider['cityId'])
            .toList();
        return PageBody(
          children: [
            heading(
              context,
              text(widget.provider, 'name'),
              'Requests are subject to provider acceptance. No service payment is processed.',
            ),
            DropdownButtonFormField<String>(
              initialValue: category,
              decoration: const InputDecoration(labelText: 'Category'),
              items: [
                for (final c in records(widget.provider['categories']))
                  DropdownMenuItem(
                    value: text(c, 'id'),
                    child: Text(text(c, 'name')),
                  ),
              ],
              onChanged: busy ? null : (v) => setState(() => category = v),
            ),
            const SizedBox(height: 12),
            DropdownButtonFormField<String>(
              initialValue: address,
              decoration: const InputDecoration(labelText: 'Address'),
              items: [
                for (final a in own)
                  DropdownMenuItem(
                    value: text(a, 'id'),
                    child: Text(
                      '${text(a, 'label')} · ${text(a, 'postalCode')}',
                    ),
                  ),
              ],
              onChanged: busy ? null : (v) => setState(() => address = v),
            ),
            if (own.isEmpty)
              const Text(
                'Add a saved address in the provider city via Account.',
              ),
            const SizedBox(height: 12),
            OutlinedButton.icon(
              onPressed: busy ? null : chooseDate,
              icon: const Icon(Icons.calendar_month),
              label: Text(
                start == null
                    ? 'Choose date and time'
                    : localDate(start!.toIso8601String()),
              ),
            ),
            DropdownButtonFormField<int>(
              initialValue: minutes,
              decoration: const InputDecoration(labelText: 'Duration'),
              items: [
                for (final n in [30, 60, 90, 120, 180, 240])
                  DropdownMenuItem(value: n, child: Text('$n minutes')),
              ],
              onChanged: busy ? null : (v) => setState(() => minutes = v!),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: detail,
              enabled: !busy,
              maxLength: 1000,
              maxLines: 4,
              decoration: const InputDecoration(
                labelText: 'Describe required work',
              ),
            ),
            if (error != null)
              Text(
                error!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            FilledButton(
              onPressed: busy ? null : submit,
              child: Text(busy ? 'Sending…' : 'Send booking request'),
            ),
          ],
        );
      },
    ),
  );
}

class BookingsPage extends StatelessWidget {
  const BookingsPage({super.key, required this.api, this.provider = false});
  final MobileApi api;
  final bool provider;
  @override
  Widget build(BuildContext context) => PagedPage(
    title: provider ? 'Incoming bookings' : 'My bookings',
    api: api,
    endpoint: provider ? '/services/me/requests' : '/service-requests',
    tile: (context, row, reload) => Card(
      child: ListTile(
        title: Text(
          provider ? text(row, 'customerName') : text(row, 'providerName'),
        ),
        subtitle: Text(
          '${text(row, 'categoryName')}\n${localDate(row['scheduledStart'])}',
        ),
        trailing: StatusPill(row['status']),
        onTap: () async {
          await openPage(
            context,
            BookingDetail(api: api, id: text(row, 'id'), provider: provider),
          );
          if (context.mounted) reload();
        },
      ),
    ),
  );
}

class BookingDetail extends StatelessWidget {
  const BookingDetail({
    super.key,
    required this.api,
    required this.id,
    required this.provider,
  });
  final MobileApi api;
  final String id;
  final bool provider;
  List<String> states(String current) {
    if (provider) {
      return switch (current) {
        'REQUESTED' => ['ACCEPTED', 'DECLINED'],
        'ACCEPTED' => ['IN_PROGRESS', 'CANCELLED'],
        'IN_PROGRESS' => ['AWAITING_CONFIRMATION'],
        _ => [],
      };
    }
    return switch (current) {
      'REQUESTED' || 'ACCEPTED' => ['CANCELLED'],
      'AWAITING_CONFIRMATION' => ['COMPLETED'],
      _ => [],
    };
  }

  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Booking details',
    load: () async => object(await api.request('GET', '/service-requests/$id')),
    builder: (context, d, reload) {
      final s = object(d['summary']);
      return PageBody(
        children: [
          heading(
            context,
            text(s, 'categoryName'),
            provider ? text(s, 'customerName') : text(s, 'providerName'),
          ),
          StatusPill(s['status']),
          Text(
            '${localDate(s['scheduledStart'])} – ${localDate(s['scheduledEnd'])}',
          ),
          Text(text(d, 'details')),
          if (d['address'] is Map) Text(addressText(object(d['address']))),
          heading(context, 'Status history'),
          for (final h in records(d['history']))
            ListTile(
              title: Text(human(h['status'])),
              subtitle: Text(localDate(h['at'])),
            ),
          for (final state in states(text(s, 'status')))
            FilledButton.tonal(
              onPressed: () async {
                if (await confirm(
                      context,
                      human(state),
                      'Confirm this booking status update.',
                    ) &&
                    context.mounted) {
                  await act(
                    context,
                    () => api.request(
                      'POST',
                      '/service-requests/$id/status',
                      body: {'status': state},
                    ),
                    reload,
                  );
                }
              },
              child: Text(human(state)),
            ),
          if (!provider && s['status'] == 'COMPLETED')
            OutlinedButton(
              onPressed: () => reviewForm(context, api, id, service: true),
              child: const Text('Write review'),
            ),
          OutlinedButton(
            onPressed: () => complaintForm(context, api, serviceId: id),
            child: const Text('Get support'),
          ),
        ],
      );
    },
  );
}

class WorkerPage extends StatelessWidget {
  const WorkerPage({super.key, required this.api, required this.courier});
  final MobileApi api;
  final bool courier;
  String get endpoint => courier ? '/delivery-partners/me' : '/services/me';
  Future<void> edit(
    BuildContext context,
    Json? data,
    VoidCallback reload,
  ) async {
    try {
      final cityList = await cities(api);
      final categories = courier
          ? <Json>[]
          : records(
              await api.request('GET', '/services/categories', auth: false),
            );
      if (!context.mounted) return;
      final d = data ?? {};
      final result = await openPage(
        context,
        EditForm(
          title: courier
              ? 'Delivery partner application'
              : 'Service provider application',
          description:
              'Your profile requires administrative approval before accepting work. This does not represent an identity-document verification.',
          fields: [
            if (!courier)
              FieldSpec(
                'name',
                'Public provider name',
                initial: text(d, 'name'),
                max: 100,
              ),
            FieldSpec(
              'cityId',
              'City',
              initial: text(
                d,
                'cityId',
                cityList.length == 1 ? text(cityList.first, 'id') : '',
              ),
              options: optionsFor(cityList),
            ),
            FieldSpec(
              'phone',
              'Mobile',
              initial: text(d, 'phone'),
              max: 10,
              keyboard: TextInputType.phone,
              validator: (v) => RegExp(r'^[6-9][0-9]{9}$').hasMatch(v)
                  ? null
                  : 'Enter a valid Indian mobile number',
            ),
            if (courier)
              FieldSpec(
                'vehicle',
                'Vehicle description',
                initial: text(d, 'vehicle'),
                max: 80,
              ),
            if (!courier) ...[
              FieldSpec('area', 'Area', initial: text(d, 'area'), max: 100),
              FieldSpec(
                'description',
                'Public service description',
                initial: text(d, 'description'),
                max: 1000,
                lines: 4,
              ),
              FieldSpec(
                'category',
                'Primary category',
                options: optionsFor(categories),
                initial:
                    d['categories'] is List &&
                        (d['categories'] as List).isNotEmpty
                    ? text(object((d['categories'] as List).first), 'id')
                    : '',
              ),
            ],
          ],
          save: (v) async {
            final body = {...v};
            if (!courier) {
              body['categoryIds'] = [body.remove('category')];
            }
            await api.request('PUT', endpoint, body: body);
            await api.refreshUser();
            return true;
          },
        ),
      );
      if (result != null && context.mounted) reload();
    } catch (e) {
      if (context.mounted) message(context, e);
    }
  }

  @override
  Widget build(BuildContext context) => ActionPage<Json?>(
    title: courier ? 'Delivery workspace' : 'Service workspace',
    load: () => optionalProfile(api, endpoint),
    builder: (context, data, reload) {
      final d = data ?? {};
      final approved = d['status'] == 'APPROVED';
      return PageBody(
        children: [
          heading(context, courier ? 'Delivery partner' : 'Service provider'),
          if (data == null)
            const Text('Apply to start the verification process.')
          else ...[
            Text(text(d, courier ? 'displayName' : 'name')),
            StatusPill(d['status']),
            if (text(d, 'reviewNote').isNotEmpty) Text(text(d, 'reviewNote')),
          ],
          if (!approved)
            FilledButton(
              onPressed: () => edit(context, data, reload),
              child: Text(data == null ? 'Apply' : 'Update application'),
            ),
          if (approved) ...[
            SwitchListTile(
              title: const Text('Available for new work'),
              value: d['available'] == true,
              onChanged: (v) => act(
                context,
                () => api.request(
                  'PUT',
                  '$endpoint/availability',
                  body: {'available': v},
                ),
                reload,
              ),
            ),
            LinkTile(
              icon: Icons.assignment_outlined,
              label: courier ? 'My assignments' : 'Incoming bookings',
              onTap: () => openPage(
                context,
                courier
                    ? PagedPage(
                        title: 'My assignments',
                        api: api,
                        endpoint: '/delivery-partners/me/assignments',
                        tile: (c, row, r) => Card(
                          child: ListTile(
                            title: Text(text(row, 'businessName')),
                            subtitle: Text(text(row, 'zoneName')),
                            trailing: StatusPill(row['status']),
                            onTap: () async {
                              await openPage(
                                c,
                                DeliveryDetail(
                                  api: api,
                                  id: text(row, 'id'),
                                  worker: true,
                                ),
                              );
                              if (c.mounted) r();
                            },
                          ),
                        ),
                      )
                    : BookingsPage(api: api, provider: true),
              ),
            ),
          ],
        ],
      );
    },
  );
}

class SellerPage extends StatelessWidget {
  const SellerPage({super.key, required this.api});
  final MobileApi api;
  Future<void> edit(
    BuildContext context,
    VoidCallback reload, [
    Json? row,
  ]) async {
    try {
      final list = await cities(api);
      if (!context.mounted) return;
      final d = row ?? {};
      final saved = await openPage(
        context,
        EditForm(
          title: row == null ? 'Register business' : 'Revise submission',
          fields: [
            FieldSpec(
              'name',
              'Business name',
              initial: text(d, 'name'),
              max: 120,
            ),
            FieldSpec(
              'category',
              'Category',
              initial: text(d, 'category'),
              max: 80,
            ),
            FieldSpec(
              'cityId',
              'City',
              initial: text(
                d,
                'cityId',
                list.length == 1 ? text(list.first, 'id') : '',
              ),
              options: optionsFor(list),
            ),
            FieldSpec('area', 'Area', initial: text(d, 'area'), max: 100),
            FieldSpec(
              'address',
              'Public business address',
              initial: text(d, 'address'),
              max: 250,
            ),
            FieldSpec(
              'description',
              'Public description',
              initial: text(d, 'description'),
              max: 1000,
              required: false,
              lines: 3,
            ),
          ],
          save: (v) => api.request(
            row == null ? 'POST' : 'PUT',
            row == null ? '/businesses' : '/businesses/${text(row, 'id')}',
            body: v,
          ),
        ),
      );
      if (saved != null && context.mounted) reload();
    } catch (e) {
      if (context.mounted) message(context, e);
    }
  }

  @override
  Widget build(BuildContext context) => ActionPage<List<Json>>(
    title: 'Business workspace',
    load: () async => records(await api.request('GET', '/businesses/mine')),
    builder: (context, rows, reload) => PageBody(
      children: [
        FilledButton.icon(
          onPressed: () => edit(context, reload),
          icon: const Icon(Icons.add_business),
          label: const Text('Register business'),
        ),
        if (rows.isEmpty) const EmptyPanel(label: 'No registered businesses.'),
        for (final b in rows)
          Card(
            child: Padding(
              padding: const EdgeInsets.all(14),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    text(b, 'name'),
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  StatusPill(b['status']),
                  Text(text(b, 'reviewNote')),
                  if (b['status'] == 'APPROVED') ...[
                    LinkTile(
                      icon: Icons.receipt_long,
                      label: 'Business orders',
                      onTap: () => openPage(
                        context,
                        OrdersPage(api: api, businessId: text(b, 'id')),
                      ),
                    ),
                    LinkTile(
                      icon: Icons.inventory_2_outlined,
                      label: 'Catalogue',
                      onTap: () => openPage(
                        context,
                        SellerCatalogue(api: api, businessId: text(b, 'id')),
                      ),
                    ),
                    LinkTile(
                      icon: Icons.edit_outlined,
                      label: 'Edit public profile',
                      onTap: () async {
                        await openPage(
                          context,
                          EditForm(
                            title: 'Public profile',
                            fields: [
                              FieldSpec(
                                'description',
                                'Description',
                                initial: text(b, 'description'),
                                max: 1000,
                                required: false,
                                lines: 3,
                              ),
                              FieldSpec(
                                'publicPhone',
                                'Public contact number',
                                initial: text(b, 'publicPhone'),
                                max: 20,
                                required: false,
                              ),
                              FieldSpec(
                                'openingHours',
                                'Opening hours',
                                initial: text(b, 'openingHours'),
                                max: 150,
                                required: false,
                              ),
                            ],
                            save: (v) => api.request(
                              'PUT',
                              '/businesses/${text(b, 'id')}/profile',
                              body: v,
                            ),
                          ),
                        );
                        if (context.mounted) reload();
                      },
                    ),
                  ] else if (b['status'] != 'SUSPENDED')
                    TextButton(
                      onPressed: () => edit(context, reload, b),
                      child: const Text('Revise submission'),
                    ),
                ],
              ),
            ),
          ),
        const Text(
          'Advanced campaigns, reports, subscriptions and administrative functions remain in the web portal.',
        ),
      ],
    ),
  );
}

class SellerCatalogue extends StatelessWidget {
  const SellerCatalogue({
    super.key,
    required this.api,
    required this.businessId,
  });
  final MobileApi api;
  final String businessId;
  Future<void> edit(
    BuildContext context,
    VoidCallback reload, [
    Json? row,
  ]) async {
    final d = row ?? {};
    final saved = await openPage(
      context,
      EditForm(
        title: row == null ? 'Add product' : 'Edit product',
        fields: [
          FieldSpec('name', 'Product name', initial: text(d, 'name'), max: 150),
          FieldSpec(
            'category',
            'Category',
            initial: text(d, 'category'),
            max: 80,
          ),
          FieldSpec(
            'description',
            'Description',
            initial: text(d, 'description'),
            max: 1000,
            required: false,
            lines: 3,
          ),
          FieldSpec(
            'price',
            'Price INR',
            initial: text(d, 'price'),
            keyboard: const TextInputType.numberWithOptions(decimal: true),
            validator: (v) =>
                num.tryParse(v) == null ||
                    !num.parse(v).isFinite ||
                    num.parse(v) < 0
                ? 'Enter a nonnegative price'
                : null,
          ),
          FieldSpec(
            'sku',
            'SKU',
            initial: text(d, 'sku'),
            max: 100,
            required: false,
          ),
          FieldSpec(
            'variantGroup',
            'Variant group',
            initial: text(d, 'variantGroup'),
            required: false,
            max: 100,
          ),
          FieldSpec(
            'variantLabel',
            'Variant label',
            initial: text(d, 'variantLabel'),
            required: false,
            max: 100,
          ),
          FieldSpec(
            'stockQuantity',
            'Tracked stock quantity (optional)',
            initial: text(d, 'stockQuantity'),
            keyboard: TextInputType.number,
            required: false,
            validator: (v) =>
                v.isEmpty ||
                    (int.tryParse(v) != null &&
                        int.parse(v) >= 0 &&
                        int.parse(v) <= 1000000)
                ? null
                : 'Enter 0–1000000',
          ),
          FieldSpec(
            'inStock',
            'In stock (manual)',
            initial: text(d, 'inStock', 'true'),
            checkbox: true,
          ),
          FieldSpec(
            'published',
            'Published',
            initial: text(d, 'published', 'false'),
            checkbox: true,
          ),
        ],
        save: (v) => api.request(
          row == null ? 'POST' : 'PUT',
          row == null
              ? '/businesses/$businessId/products'
              : '/products/${text(row, 'id')}',
          body: {
            ...v,
            'price': num.parse(v['price'] as String),
            'stockQuantity': int.tryParse(v['stockQuantity'] as String),
          },
        ),
      ),
    );
    if (saved != null && context.mounted) reload();
  }

  @override
  Widget build(BuildContext context) => ActionPage<List<Json>>(
    title: 'Catalogue',
    load: () async => records(
      await api.request(
        'GET',
        '/businesses/$businessId/products/mine',
        query: {'size': '100'},
      ),
    ),
    builder: (context, rows, reload) => PageBody(
      children: [
        FilledButton.icon(
          onPressed: () => edit(context, reload),
          icon: const Icon(Icons.add),
          label: const Text('Add product'),
        ),
        if (rows.isEmpty) const EmptyPanel(),
        for (final p in rows)
          Card(
            child: ListTile(
              title: Text(text(p, 'name')),
              subtitle: Text(
                '${money(p['price'])} · ${p['published'] == true ? 'Published' : 'Draft/unpublished'}',
              ),
              onTap: () => edit(context, reload, p),
              trailing: IconButton(
                tooltip: 'Unpublish',
                icon: const Icon(Icons.visibility_off_outlined),
                onPressed: () async {
                  if (await confirm(
                        context,
                        'Unpublish product?',
                        'Order history will be retained.',
                      ) &&
                      context.mounted) {
                    await act(
                      context,
                      () => api.request('DELETE', '/products/${text(p, 'id')}'),
                      reload,
                    );
                  }
                },
              ),
            ),
          ),
        const Text('Manage product images using the web portal.'),
      ],
    ),
  );
}
