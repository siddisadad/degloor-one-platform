// Keep the established Flutter Material API until the separate material package is adopted.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import '../core/api.dart';
import '../core/ui.dart';
import 'account.dart';

class ProductTile extends StatelessWidget {
  const ProductTile({super.key, required this.api, required this.product});
  final MobileApi api;
  final Json product;
  @override
  Widget build(BuildContext context) => Card(
    child: Padding(
      padding: const EdgeInsets.all(12),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          ClipRRect(
            borderRadius: BorderRadius.circular(12),
            child: product['hasImage'] == true
                ? Image.network(
                    api
                        .url('/products/${text(product, 'id')}/image')
                        .toString(),
                    width: 76,
                    height: 76,
                    fit: BoxFit.cover,
                    errorBuilder: (_, _, _) => const SizedBox(
                      width: 76,
                      height: 76,
                      child: Icon(
                        Icons.shopping_bag_outlined,
                        color: brandGreen,
                      ),
                    ),
                  )
                : const SizedBox(
                    width: 76,
                    height: 76,
                    child: Icon(
                      Icons.shopping_bag_outlined,
                      color: brandGreen,
                      size: 38,
                    ),
                  ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  text(product, 'name'),
                  style: Theme.of(context).textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.bold,
                  ),
                ),
                if (text(product, 'variantLabel').isNotEmpty)
                  Text(text(product, 'variantLabel')),
                if (text(product, 'description').isNotEmpty)
                  Text(
                    text(product, 'description'),
                    maxLines: 2,
                    overflow: TextOverflow.ellipsis,
                  ),
                Text(
                  money(product['price']),
                  style: const TextStyle(
                    fontSize: 18,
                    fontWeight: FontWeight.bold,
                    color: brandGreen,
                  ),
                ),
                Text(product['inStock'] == true ? 'In stock' : 'Out of stock'),
                Align(
                  alignment: Alignment.centerLeft,
                  child: FilledButton.tonalIcon(
                    onPressed: product['inStock'] == true
                        ? () async {
                            if (!await requireSignIn(context, api) ||
                                !context.mounted) {
                              return;
                            }
                            await act(context, () async {
                              await api.addToCart(text(product, 'id'));
                              if (context.mounted) {
                                message(context, 'Added to cart');
                              }
                            }, () {});
                          }
                        : null,
                    icon: const Icon(Icons.add_shopping_cart),
                    label: Text(tr(context, 'Add to cart')),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    ),
  );
}

class BusinessPage extends StatelessWidget {
  const BusinessPage({super.key, required this.api, required this.id});
  final MobileApi api;
  final String id;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Business details',
    load: () async =>
        object(await api.request('GET', '/businesses/$id', auth: false)),
    builder: (context, b, reload) => PageBody(
      children: [
        heading(
          context,
          text(b, 'name'),
          '${text(b, 'category')} · ${text(b, 'area')}',
        ),
        if (b['isDemo'] == true)
          const Text('Demo listing — not a real business')
        else
          const Row(
            children: [
              Icon(Icons.verified, color: brandGreen),
              SizedBox(width: 6),
              Text('Platform-approved business'),
            ],
          ),
        Text(text(b, 'description')),
        Text(text(b, 'address')),
        if (text(b, 'openingHours').isNotEmpty)
          Text('Hours: ${text(b, 'openingHours')}'),
        if (text(b, 'publicPhone').isNotEmpty)
          Text('Public phone: ${text(b, 'publicPhone')}'),
        LinkTile(
          icon: Icons.shopping_bag_outlined,
          label: 'Products',
          onTap: () => openPage(
            context,
            PagedPage(
              title: 'Products',
              api: api,
              endpoint: '/businesses/$id/products',
              auth: false,
              tile: (c, p, r) => ProductTile(api: api, product: p),
            ),
          ),
        ),
        LinkTile(
          icon: Icons.local_offer_outlined,
          label: 'Offers',
          onTap: () => openPage(
            context,
            PagedPage(
              title: 'Offers',
              api: api,
              endpoint: '/offers',
              auth: false,
              query: {'businessId': id},
              tile: (c, o, r) => Card(
                child: ListTile(
                  title: Text(text(o, 'title')),
                  subtitle: Text(
                    '${text(o, 'description')}\nMinimum basket ${money(o['minimumSubtotal'])}',
                  ),
                ),
              ),
            ),
          ),
        ),
        LinkTile(
          icon: Icons.star_outline,
          label: 'Reviews',
          onTap: () => openPage(
            context,
            ReviewsPage(api: api, endpoint: '/businesses/$id/reviews'),
          ),
        ),
      ],
    ),
  );
}

class ReviewsPage extends StatelessWidget {
  const ReviewsPage({super.key, required this.api, required this.endpoint});
  final MobileApi api;
  final String endpoint;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Reviews',
    load: () async => object(
      await api.request('GET', endpoint, auth: false, query: {'size': '100'}),
    ),
    builder: (context, data, reload) => PageBody(
      children: [
        heading(
          context,
          'Customer reviews',
          '${text(data, 'averageRating', '0')} / 5 · ${text(data, 'reviewCount', '0')} reviews',
        ),
        if (records(data['items']).isEmpty)
          const EmptyPanel(label: 'No published reviews.'),
        for (final r in records(data['items']))
          Card(
            child: ListTile(
              title: Text('★ ${text(r, 'rating')} / 5'),
              subtitle: Text(text(r, 'comment')),
              trailing: IconButton(
                icon: const Icon(Icons.flag_outlined),
                tooltip: 'Report review',
                onPressed: () async {
                  if (!await requireSignIn(context, api) || !context.mounted) {
                    return;
                  }
                  await openPage(
                    context,
                    EditForm(
                      title: 'Report review',
                      fields: const [
                        FieldSpec('reason', 'Reason', max: 500, lines: 3),
                      ],
                      save: (v) => api.request(
                        'POST',
                        '/reviews/${text(r, 'id')}/reports',
                        body: v,
                      ),
                    ),
                  );
                },
              ),
            ),
          ),
      ],
    ),
  );
}

Future<void> reviewForm(
  BuildContext context,
  MobileApi api,
  String id, {
  bool service = false,
}) async {
  await openPage(
    context,
    EditForm(
      title: 'Review completed transaction',
      description:
          'Your rating and comment will be public. Do not include your address or private contact details.',
      fields: const [
        FieldSpec(
          'rating',
          'Stars',
          initial: '5',
          options: {'1': '1', '2': '2', '3': '3', '4': '4', '5': '5'},
        ),
        FieldSpec('comment', 'Comment', required: false, lines: 3, max: 1000),
      ],
      save: (v) => api.request(
        'POST',
        '/reviews',
        body: {
          service ? 'serviceRequestId' : 'orderId': id,
          'rating': int.parse(v['rating'] as String),
          'comment': v['comment'],
        },
      ),
    ),
  );
}

class CartPage extends StatelessWidget {
  const CartPage({super.key, required this.api});
  final MobileApi api;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Cart',
    load: () async => object(await api.request('GET', '/cart')),
    builder: (context, cart, reload) {
      final items = records(cart['items']);
      final pending = api.pendingCheckout != null;
      return PageBody(
        children: [
          if (pending)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(14),
                child: Column(
                  children: [
                    const Text(
                      'A previous checkout may have been submitted. Recover its result before changing your cart.',
                    ),
                    FilledButton(
                      onPressed: () => act(context, () async {
                        final result = await api.checkout();
                        if (context.mounted) {
                          final id = text(object(result['summary']), 'id');
                          message(
                            context,
                            'Recovered order $id. Open My orders to view it.',
                          );
                        }
                      }, reload),
                      child: const Text('Recover previous checkout'),
                    ),
                  ],
                ),
              ),
            ),
          if (items.isEmpty && !pending)
            const EmptyPanel(label: 'Your cart is empty.'),
          for (final item in items)
            Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      text(item, 'businessName'),
                      style: Theme.of(context).textTheme.labelLarge,
                    ),
                    Text(
                      text(item, 'name'),
                      style: Theme.of(context).textTheme.titleMedium,
                    ),
                    Text('${money(item['unitPrice'])} × ${item['quantity']}'),
                    if (item['available'] != true)
                      const Text(
                        'Item unavailable. Remove it or revise quantity.',
                      ),
                    Wrap(
                      spacing: 8,
                      crossAxisAlignment: WrapCrossAlignment.center,
                      children: [
                        IconButton(
                          tooltip: 'Decrease quantity',
                          onPressed: pending || item['quantity'] == 1
                              ? null
                              : () => act(
                                  context,
                                  () => api.request(
                                    'PUT',
                                    '/cart/items/${text(item, 'id')}',
                                    body: {
                                      'quantity': (item['quantity'] as int) - 1,
                                    },
                                  ),
                                  reload,
                                ),
                          icon: const Icon(Icons.remove_circle_outline),
                        ),
                        Text('${item['quantity']}'),
                        IconButton(
                          tooltip: 'Increase quantity',
                          onPressed: pending || item['quantity'] == 99
                              ? null
                              : () => act(
                                  context,
                                  () => api.request(
                                    'PUT',
                                    '/cart/items/${text(item, 'id')}',
                                    body: {
                                      'quantity': (item['quantity'] as int) + 1,
                                    },
                                  ),
                                  reload,
                                ),
                          icon: const Icon(Icons.add_circle_outline),
                        ),
                        TextButton(
                          onPressed: pending
                              ? null
                              : () => act(
                                  context,
                                  () => api.request(
                                    'DELETE',
                                    '/cart/items/${text(item, 'id')}',
                                  ),
                                  reload,
                                ),
                          child: const Text('Remove'),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          if (items.isNotEmpty) ...[
            heading(context, 'Order estimate'),
            ListTile(
              title: const Text('Merchandise'),
              trailing: Text(money(cart['subtotal'])),
            ),
            if (cart['appliedOffer'] is Map)
              ListTile(
                title: Text(text(object(cart['appliedOffer']), 'title')),
                trailing: Text('- ${money(cart['discountAmount'])}'),
              ),
            ListTile(
              title: const Text('Net subtotal'),
              trailing: Text(money(cart['netSubtotal'] ?? cart['subtotal'])),
            ),
            FilledButton(
              onPressed: pending || cart['checkoutReady'] != true
                  ? null
                  : () async {
                      await openPage(
                        context,
                        CheckoutPage(api: api, cart: cart),
                      );
                      if (context.mounted) reload();
                    },
              child: const Text('Review checkout'),
            ),
          ],
        ],
      );
    },
  );
}

class CheckoutPage extends StatefulWidget {
  const CheckoutPage({super.key, required this.api, required this.cart});
  final MobileApi api;
  final Json cart;
  @override
  State<CheckoutPage> createState() => _CheckoutPageState();
}

class _CheckoutPageState extends State<CheckoutPage> {
  late Future<List<dynamic>> future;
  String mode = 'PICKUP', payment = 'CASH';
  String? addressId;
  Json? deliveryOptions;
  bool loadingZone = false, busy = false;
  int zoneEpoch = 0;
  String? failure;
  @override
  void initState() {
    super.initState();
    future = load();
  }

  Future<List<dynamic>> load() => Future.wait([
    addresses(widget.api),
    widget.api.request('GET', '/payments/options'),
  ]);
  Future<void> chooseAddress(String? id) async {
    final epoch = ++zoneEpoch;
    setState(() {
      addressId = id;
      deliveryOptions = null;
      loadingZone = id != null;
      failure = null;
      if (mode == 'PLATFORM_DELIVERY') mode = 'BUSINESS_DELIVERY';
    });
    if (id == null) return;
    try {
      final o = object(
        await widget.api.request(
          'GET',
          '/delivery/options',
          query: {'addressId': id},
        ),
      );
      if (mounted && epoch == zoneEpoch) setState(() => deliveryOptions = o);
    } catch (e) {
      if (mounted && epoch == zoneEpoch) setState(() => failure = e.toString());
    } finally {
      if (mounted && epoch == zoneEpoch) setState(() => loadingZone = false);
    }
  }

  Future<void> submit() async {
    if (busy) return;
    final snapshot = widget.api.pendingCheckout;
    if (snapshot == null && mode != 'PICKUP' && addressId == null) {
      setState(() => failure = 'Select a saved address.');
      return;
    }
    if (snapshot == null &&
        mode == 'PLATFORM_DELIVERY' &&
        deliveryOptions?['platformAvailable'] != true) {
      setState(() => failure = 'Platform delivery is unavailable.');
      return;
    }
    setState(() {
      busy = true;
      failure = null;
    });
    try {
      final order = await widget.api.checkout(
        snapshot != null
            ? null
            : {
                'quote': widget.cart['quote'],
                'fulfillment': mode == 'PICKUP' ? 'PICKUP' : 'DELIVERY',
                'addressId': mode == 'PICKUP' ? null : addressId,
                'deliveryMode': mode,
                'paymentMethod': payment,
                if (mode == 'PLATFORM_DELIVERY')
                  'expectedDeliveryFee': deliveryOptions!['platformFee'],
              },
      );
      if (mounted) {
        final id = text(object(order['summary']), 'id');
        // Cart refreshes when checkout closes; order is accessible from My orders.
        message(
          context,
          'Order placed: ${id.substring(0, 8)}. Open My orders to track or complete sandbox payment.',
        );
        Navigator.pop(context, id);
      }
    } catch (e) {
      if (mounted) setState(() => failure = e.toString());
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Checkout')),
    body: FutureBuilder<List<dynamic>>(
      future: future,
      builder: (context, s) {
        if (s.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (s.hasError) {
          return ErrorPanel(s.error!, () => setState(() => future = load()));
        }
        final list = s.data![0] as List<Json>,
            paymentOptions = object(s.data![1]);
        final pending = widget.api.pendingCheckout != null;
        final fee = mode == 'PLATFORM_DELIVERY'
            ? (deliveryOptions?['platformFee'] as num? ?? 0)
            : 0;
        final total =
            (widget.cart['netSubtotal'] as num? ??
                widget.cart['subtotal'] as num? ??
                0) +
            fee;
        return PageBody(
          children: [
            if (pending)
              const Text(
                'The outcome is uncertain. Retry the exact previous checkout; do not submit a new order.',
              ),
            heading(context, 'Fulfillment'),
            DropdownButtonFormField<String>(
              initialValue: mode,
              decoration: const InputDecoration(labelText: 'Method'),
              items: [
                const DropdownMenuItem(value: 'PICKUP', child: Text('Pickup')),
                const DropdownMenuItem(
                  value: 'BUSINESS_DELIVERY',
                  child: Text('Business delivery'),
                ),
                if (deliveryOptions?['platformAvailable'] == true)
                  const DropdownMenuItem(
                    value: 'PLATFORM_DELIVERY',
                    child: Text('Platform delivery'),
                  ),
              ],
              onChanged: busy || pending
                  ? null
                  : (v) => setState(() => mode = v!),
            ),
            if (mode != 'PICKUP') ...[
              const SizedBox(height: 12),
              DropdownButtonFormField<String>(
                initialValue: addressId,
                decoration: const InputDecoration(labelText: 'Saved address'),
                isExpanded: true,
                items: [
                  for (final a in list)
                    DropdownMenuItem(
                      value: text(a, 'id'),
                      child: Text(
                        '${text(a, 'label')} · ${text(a, 'postalCode')}',
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                ],
                onChanged: busy || pending ? null : chooseAddress,
              ),
              if (list.isEmpty)
                const Text('Add an address in Account, then reopen checkout.'),
              if (loadingZone) const LinearProgressIndicator(),
              if (deliveryOptions?['platformAvailable'] == true)
                Text(
                  'Platform delivery available: ${money(deliveryOptions!['platformFee'])}',
                ),
            ],
            heading(context, 'Payment'),
            DropdownButtonFormField<String>(
              initialValue: payment,
              decoration: const InputDecoration(labelText: 'Method'),
              items: [
                const DropdownMenuItem(value: 'CASH', child: Text('Cash')),
                if (paymentOptions['sandboxEnabled'] == true)
                  const DropdownMenuItem(
                    value: 'UPI_SANDBOX',
                    child: Text('UPI simulation (test only)'),
                  ),
              ],
              onChanged: pending || busy
                  ? null
                  : (v) => setState(() => payment = v!),
            ),
            if (payment == 'UPI_SANDBOX')
              const Text(
                'Local simulation only. No real UPI payment or transfer.',
              ),
            heading(context, 'Review total'),
            ListTile(
              title: const Text('Merchandise after discount'),
              trailing: Text(
                money(widget.cart['netSubtotal'] ?? widget.cart['subtotal']),
              ),
            ),
            ListTile(
              title: const Text('Delivery fee'),
              trailing: Text(money(fee)),
            ),
            ListTile(
              title: const Text('Total'),
              trailing: Text(
                money(total),
                style: const TextStyle(
                  fontSize: 22,
                  fontWeight: FontWeight.bold,
                ),
              ),
            ),
            if (failure != null)
              Text(
                failure!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            FilledButton(
              onPressed: busy || loadingZone ? null : submit,
              child: Text(
                busy
                    ? 'Submitting…'
                    : pending
                    ? 'Recover checkout'
                    : 'Place order',
              ),
            ),
            if (!pending)
              const Text(
                'The server revalidates stock, current offers and the delivery fee. On a conflict, return to the cart and review the updated quote.',
              ),
          ],
        );
      },
    ),
  );
}

class OrdersPage extends StatelessWidget {
  const OrdersPage({super.key, required this.api, this.businessId});
  final MobileApi api;
  final String? businessId;
  @override
  Widget build(BuildContext context) => PagedPage(
    title: businessId == null ? 'My orders' : 'Business orders',
    api: api,
    endpoint: businessId == null ? '/orders' : '/businesses/$businessId/orders',
    tile: (context, o, reload) => Card(
      child: ListTile(
        title: Text(text(o, 'businessName')),
        subtitle: Text(
          '${money(o['total'])} · ${localDate(o['createdAt'])}\nPayment: ${human(o['paymentStatus'])}',
        ),
        trailing: StatusPill(o['status']),
        onTap: () async {
          await openPage(
            context,
            OrderPage(api: api, id: text(o, 'id'), businessId: businessId),
          );
          if (context.mounted) reload();
        },
      ),
    ),
  );
}

class OrderPage extends StatelessWidget {
  const OrderPage({
    super.key,
    required this.api,
    required this.id,
    this.businessId,
  });
  final MobileApi api;
  final String id;
  final String? businessId;
  String get endpoint =>
      businessId == null ? '/orders/$id' : '/businesses/$businessId/orders/$id';

  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Order details',
    load: () async => object(await api.request('GET', endpoint)),
    builder: (context, data, reload) {
      final o = object(data['summary']);
      return PageBody(
        children: [
          heading(context, text(o, 'businessName'), 'Order $id'),
          StatusPill(o['status']),
          Text(
            'Payment: ${human(o['paymentMethod'])} · ${human(o['paymentStatus'])}',
          ),
          Text('Fulfillment: ${human(o['deliveryMode'])}'),
          if (data['deliveryAddress'] is Map)
            Text(addressText(object(data['deliveryAddress']))),
          heading(context, 'Items'),
          for (final i in records(data['items']))
            ListTile(
              title: Text(text(i, 'name')),
              subtitle: Text(text(i, 'variantLabel')),
              trailing: Text('${i['quantity']} × ${money(i['unitPrice'])}'),
            ),
          ListTile(
            title: const Text('Discount'),
            trailing: Text(money(o['discountAmount'])),
          ),
          ListTile(
            title: const Text('Delivery fee'),
            trailing: Text(money(o['deliveryFee'])),
          ),
          ListTile(
            title: const Text('Total'),
            trailing: Text(
              money(o['total']),
              style: const TextStyle(fontSize: 20, fontWeight: FontWeight.bold),
            ),
          ),
          heading(context, 'Order history'),
          for (final h in records(data['history']))
            ListTile(
              leading: const Icon(Icons.check_circle_outline),
              title: Text(human(h['status'])),
              subtitle: Text(localDate(h['at'])),
            ),
          if (o['deliveryId'] != null)
            LinkTile(
              icon: Icons.local_shipping_outlined,
              label: 'Delivery tracking',
              subtitle: human(o['deliveryStatus']),
              onTap: () => openPage(
                context,
                DeliveryDetail(api: api, id: text(o, 'deliveryId')),
              ),
            ),
          if (businessId == null) ...[
            if (o['status'] == 'PLACED' && o['paymentStatus'] != 'SUCCESS')
              OutlinedButton(
                onPressed: () async {
                  if (await confirm(
                        context,
                        'Cancel order?',
                        'Cancellation is available only before acceptance.',
                        action: 'Cancel order',
                      ) &&
                      context.mounted) {
                    await act(
                      context,
                      () => api.request('POST', '$endpoint/cancel'),
                      reload,
                    );
                  }
                },
                child: const Text('Cancel order'),
              ),
            if (o['paymentMethod'] == 'UPI_SANDBOX' &&
                o['status'] == 'PLACED' &&
                o['paymentStatus'] != 'SUCCESS')
              FilledButton(
                onPressed: () async {
                  await openPage(context, PaymentPage(api: api, orderId: id));
                  if (context.mounted) reload();
                },
                child: const Text('UPI simulation'),
              ),
            if (o['status'] == 'COMPLETED')
              OutlinedButton(
                onPressed: () => reviewForm(context, api, id),
                child: const Text('Write a review'),
              ),
            OutlinedButton(
              onPressed: () => complaintForm(context, api, orderId: id),
              child: const Text('Get support'),
            ),
          ] else
            for (final state in ownerNextStates(o))
              FilledButton.tonal(
                onPressed: () async {
                  final cash =
                      state == 'COMPLETED' && isCashPayment(o['paymentMethod']);
                  if (await confirm(
                        context,
                        human(state),
                        cash
                            ? 'Confirm cash was collected in person.'
                            : 'Confirm order status update.',
                        action: cash ? 'Cash collected' : 'Confirm',
                      ) &&
                      context.mounted) {
                    await act(
                      context,
                      () => api.request(
                        'POST',
                        '$endpoint/status',
                        body: {'status': state, 'cashCollected': cash},
                      ),
                      reload,
                    );
                  }
                },
                child: Text(human(state)),
              ),
        ],
      );
    },
  );
}

String addressText(Json a) => [
  text(a, 'recipientName'),
  text(a, 'line1'),
  text(a, 'line2'),
  text(a, 'area'),
  text(a, 'postalCode'),
  text(a, 'phone'),
].where((v) => v.isNotEmpty).join(', ');

class PaymentPage extends StatelessWidget {
  const PaymentPage({super.key, required this.api, required this.orderId});
  final MobileApi api;
  final String orderId;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Test payment',
    load: () async =>
        object(await api.request('GET', '/payments/orders/$orderId')),
    builder: (context, data, reload) {
      final p = object(data['payment']);
      final attempts = records(data['attempts']);
      final pending = attempts.where((a) => a['status'] == 'PENDING').toList();
      return PageBody(
        children: [
          heading(
            context,
            'Local payment simulation',
            'No real money will be transferred.',
          ),
          StatusPill(p['status']),
          Text('Order payment: ${money(p['amount'])}'),
          if (p['status'] != 'SUCCESS' &&
              p['status'] != 'CANCELLED' &&
              pending.isEmpty)
            FilledButton(
              onPressed: () => act(
                context,
                () => api.request(
                  'POST',
                  '/payments/create',
                  body: {'orderId': orderId},
                ),
                reload,
              ),
              child: const Text('Create test payment attempt'),
            ),
          for (final a in attempts)
            Card(
              child: ListTile(
                title: Text('Test attempt ${text(a, 'id').substring(0, 8)}'),
                trailing: StatusPill(a['status']),
              ),
            ),
          if (pending.isNotEmpty)
            for (final outcome in ['SUCCESS', 'FAILED'])
              OutlinedButton(
                onPressed: () => act(
                  context,
                  () => api.request(
                    'POST',
                    '/payments/sandbox/${text(pending.first, 'id')}/simulate',
                    body: {'outcome': outcome},
                  ),
                  reload,
                ),
                child: Text('Simulate $outcome'),
              ),
        ],
      );
    },
  );
}

class DeliveryDetail extends StatelessWidget {
  const DeliveryDetail({
    super.key,
    required this.api,
    required this.id,
    this.worker = false,
  });
  final MobileApi api;
  final String id;
  final bool worker;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Delivery tracking',
    load: () async => object(await api.request('GET', '/deliveries/$id')),
    builder: (context, data, reload) {
      final d = object(data['summary']);
      final status = text(d, 'status');
      final cash = isCashPayment(d['paymentMethod']);
      return PageBody(
        children: [
          heading(context, text(d, 'businessName'), text(d, 'zoneName')),
          StatusPill(status),
          Text('Seller status: ${human(d['orderStatus'])}'),
          if (text(data, 'pickupAddress').isNotEmpty)
            Text('Pickup: ${text(data, 'pickupAddress')}'),
          if (data['deliveryAddress'] is Map)
            Text(
              'Destination: ${addressText(object(data['deliveryAddress']))}',
            ),
          if (worker && status == 'ASSIGNED')
            Row(
              children: [
                Expanded(
                  child: FilledButton(
                    onPressed: () => act(
                      context,
                      () => api.request(
                        'POST',
                        '/deliveries/$id/accept',
                        body: {'accept': true},
                      ),
                      reload,
                    ),
                    child: const Text('Accept'),
                  ),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: OutlinedButton(
                    onPressed: () => act(
                      context,
                      () => api.request(
                        'POST',
                        '/deliveries/$id/accept',
                        body: {'accept': false},
                      ),
                      reload,
                    ),
                    child: const Text('Decline'),
                  ),
                ),
              ],
            ),
          if (worker &&
              ((status == 'ACCEPTED' && d['orderStatus'] == 'READY') ||
                  status == 'PICKED_UP' ||
                  status == 'IN_TRANSIT'))
            FilledButton(
              onPressed: () async {
                final next = status == 'ACCEPTED'
                    ? 'PICKED_UP'
                    : status == 'PICKED_UP'
                    ? 'IN_TRANSIT'
                    : 'DELIVERED';
                final collect = next == 'DELIVERED' && cash;
                if (await confirm(
                      context,
                      human(next),
                      collect
                          ? 'Confirm you collected ${money(d['total'])} in cash.'
                          : 'Confirm the actual delivery status.',
                      action: collect ? 'Cash collected' : 'Confirm',
                    ) &&
                    context.mounted) {
                  await act(
                    context,
                    () => api.request(
                      'POST',
                      '/deliveries/$id/status',
                      body: {'status': next, 'cashCollected': collect},
                    ),
                    reload,
                  );
                }
              },
              child: Text(
                status == 'ACCEPTED'
                    ? 'Confirm pickup'
                    : status == 'PICKED_UP'
                    ? 'Start transit'
                    : 'Confirm delivery',
              ),
            ),
          heading(context, 'Tracking history'),
          for (final h in records(data['history']))
            ListTile(
              title: Text(human(h['event'])),
              subtitle: Text(localDate(h['at'])),
            ),
          const Text(
            'Status tracking only; GPS and OTP are not part of this preview.',
          ),
        ],
      );
    },
  );
}
