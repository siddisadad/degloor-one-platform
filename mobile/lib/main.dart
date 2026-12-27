// Keep the established Flutter Material API until the separate material package is adopted.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';

import 'core/api.dart';
import 'core/ui.dart';
import 'features/account.dart';
import 'features/commerce.dart';
import 'features/jobs.dart';
import 'features/workspaces.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  try {
    runApp(DegloorOne(api: MobileApi()));
  } catch (e) {
    runApp(
      MaterialApp(
        home: Scaffold(
          body: Center(
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Text(e.toString()),
            ),
          ),
        ),
      ),
    );
  }
}

class DegloorOne extends StatefulWidget {
  const DegloorOne({super.key, required this.api});
  final MobileApi api;
  @override
  State<DegloorOne> createState() => _DegloorOneState();
}

class _DegloorOneState extends State<DegloorOne> {
  final nav = GlobalKey<NavigatorState>();
  Locale locale = const Locale('en');
  bool wasSignedIn = false;
  @override
  void initState() {
    super.initState();
    wasSignedIn = widget.api.signedIn;
    widget.api.addListener(changed);
  }

  void changed() {
    final signed = widget.api.signedIn;
    // Clear every private route and discard its state if the user is signed out
    // or refresh is rejected after a suspension/revocation.
    if (wasSignedIn && !signed) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (mounted) nav.currentState?.popUntil((r) => r.isFirst);
      });
    }
    wasSignedIn = signed;
    if (mounted) setState(() {});
  }

  @override
  void dispose() {
    widget.api.removeListener(changed);
    widget.api.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => MaterialApp(
    navigatorKey: nav,
    debugShowCheckedModeBanner: false,
    title: 'DEGLOOR ONE',
    locale: locale,
    supportedLocales: const [Locale('en'), Locale('hi'), Locale('mr')],
    // ignore: deprecated_member_use
    localizationsDelegates: GlobalMaterialLocalizations.delegates,
    theme: ThemeData(
      useMaterial3: true,
      colorScheme: ColorScheme.fromSeed(
        seedColor: brandGreen,
        surface: Colors.white,
      ),
      scaffoldBackgroundColor: canvas,
      appBarTheme: const AppBarTheme(
        backgroundColor: canvas,
        foregroundColor: brandInk,
      ),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: Colors.white,
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(13)),
      ),
      cardTheme: CardThemeData(
        color: Colors.white,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(16),
          side: const BorderSide(color: Color(0xffe1e8e3)),
        ),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(minimumSize: const Size(48, 46)),
      ),
    ),
    home: AppShell(
      api: widget.api,
      locale: locale,
      onLocale: (v) => setState(() => locale = v),
    ),
  );
}

class AppShell extends StatefulWidget {
  const AppShell({
    super.key,
    required this.api,
    required this.locale,
    required this.onLocale,
  });
  final MobileApi api;
  final Locale locale;
  final ValueChanged<Locale> onLocale;
  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  int tab = 0, serial = 0;
  String? cityId;
  List<Json> cityList = [];
  String? error;
  bool loading = true;
  @override
  void initState() {
    super.initState();
    loadCities();
  }

  Future<void> loadCities() async {
    setState(() {
      loading = true;
      error = null;
    });
    try {
      final c = await cities(widget.api);
      if (!mounted) return;
      setState(() {
        cityList = c;
        cityId = c.isEmpty ? null : text(c.first, 'id');
        loading = false;
      });
    } catch (e) {
      if (mounted) {
        setState(() {
          error = e.toString();
          loading = false;
        });
      }
    }
  }

  void changeTab(int i) {
    setState(() {
      tab = i;
      serial++;
    });
  }

  @override
  Widget build(BuildContext context) {
    final api = widget.api;
    final labels = ['Explore', 'Services', 'Jobs', 'Cart', 'Account'];
    return Scaffold(
      appBar: AppBar(
        title: const Text(
          'DEGLOOR ONE',
          style: TextStyle(fontWeight: FontWeight.w900, letterSpacing: 1.3),
        ),
        actions: [
          IconButton(
            tooltip: tr(context, 'Inbox'),
            onPressed: () async {
              if (await requireSignIn(context, api) && context.mounted) {
                await openPage(context, InboxPage(api: api));
              }
            },
            icon: const Icon(Icons.notifications_none),
          ),
        ],
      ),
      body: loading
          ? const Center(child: CircularProgressIndicator())
          : error != null
          ? ErrorPanel(error!, loadCities)
          : cityId == null
          ? const EmptyPanel(label: 'No configured service cities.')
          : switch (tab) {
              0 => Discovery(
                key: ValueKey('explore-$cityId-$serial'),
                api: api,
                cityId: cityId!,
                cityList: cityList,
                selectCity: (id) => setState(() => cityId = id),
              ),
              1 => Discovery(
                key: ValueKey('service-$cityId-$serial'),
                api: api,
                cityId: cityId!,
                cityList: cityList,
                selectCity: (id) => setState(() => cityId = id),
                type: 'service',
              ),
              2 => Discovery(
                key: ValueKey('jobs-$cityId-$serial'),
                api: api,
                cityId: cityId!,
                cityList: cityList,
                selectCity: (id) => setState(() => cityId = id),
                type: 'job',
              ),
              3 =>
                api.signedIn
                    ? CartPage(
                        key: ValueKey('cart-${api.generation}-$serial'),
                        api: api,
                      )
                    : SignInPrompt(api: api),
              _ => AccountHome(
                api: api,
                locale: widget.locale,
                onLocale: widget.onLocale,
              ),
            },
      bottomNavigationBar: NavigationBar(
        selectedIndex: tab,
        onDestinationSelected: changeTab,
        labelBehavior: NavigationDestinationLabelBehavior.alwaysShow,
        destinations: [
          for (final entry in [
            (Icons.home_outlined, Icons.home, 0),
            (Icons.handyman_outlined, Icons.handyman, 1),
            (Icons.work_outline, Icons.work, 2),
            (Icons.shopping_cart_outlined, Icons.shopping_cart, 3),
            (Icons.person_outline, Icons.person, 4),
          ])
            NavigationDestination(
              icon: Icon(entry.$1),
              selectedIcon: Icon(entry.$2),
              label: tr(context, labels[entry.$3]),
            ),
        ],
      ),
    );
  }
}

class SignInPrompt extends StatelessWidget {
  const SignInPrompt({super.key, required this.api});
  final MobileApi api;
  @override
  Widget build(BuildContext context) => PageBody(
    children: [
      const SizedBox(height: 36),
      const Icon(Icons.lock_outline, size: 56, color: brandGreen),
      heading(context, 'Please sign in first.'),
      FilledButton(
        onPressed: () => requireSignIn(context, api),
        child: Text(tr(context, 'Sign in')),
      ),
    ],
  );
}

class AccountHome extends StatelessWidget {
  const AccountHome({
    super.key,
    required this.api,
    required this.locale,
    required this.onLocale,
  });
  final MobileApi api;
  final Locale locale;
  final ValueChanged<Locale> onLocale;
  @override
  Widget build(BuildContext context) => PageBody(
    children: [
      heading(context, 'My account'),
      if (api.signedIn) ...[
        Card(
          child: ListTile(
            leading: const CircleAvatar(child: Icon(Icons.person)),
            title: Text(text(api.session!.user, 'displayName')),
            subtitle: Text(text(api.session!.user, 'email')),
            trailing: IconButton(
              onPressed: () => profileEdit(context, api),
              icon: const Icon(Icons.edit_outlined),
              tooltip: 'Edit profile',
            ),
          ),
        ),
        LinkTile(
          icon: Icons.receipt_long,
          label: 'My orders',
          onTap: () => openPage(context, OrdersPage(api: api)),
        ),
        LinkTile(
          icon: Icons.location_on_outlined,
          label: 'Saved addresses',
          onTap: () => openPage(context, AddressPage(api: api)),
        ),
        LinkTile(
          icon: Icons.calendar_month_outlined,
          label: 'My bookings',
          onTap: () => openPage(context, BookingsPage(api: api)),
        ),
        LinkTile(
          icon: Icons.mail_outline,
          label: 'Inbox',
          onTap: () => openPage(context, InboxPage(api: api)),
        ),
        LinkTile(
          icon: Icons.support_agent,
          label: 'Support',
          onTap: () => openPage(context, SupportPage(api: api)),
        ),
        heading(context, 'Work & business'),
        LinkTile(
          icon: Icons.badge_outlined,
          label: 'Job seeker profile',
          onTap: () => seekerProfile(context, api),
        ),
        LinkTile(
          icon: Icons.work_outline,
          label: 'My applications',
          onTap: () => openPage(context, ApplicationsPage(api: api)),
        ),
        LinkTile(
          icon: Icons.storefront_outlined,
          label: 'Business workspace',
          onTap: () => openPage(context, SellerPage(api: api)),
        ),
        LinkTile(
          icon: Icons.handyman_outlined,
          label: 'Service workspace',
          onTap: () => openPage(context, WorkerPage(api: api, courier: false)),
        ),
        LinkTile(
          icon: Icons.delivery_dining_outlined,
          label: 'Delivery workspace',
          onTap: () => openPage(context, WorkerPage(api: api, courier: true)),
        ),
        OutlinedButton(
          onPressed: () async {
            if (await confirm(
                  context,
                  'Sign out?',
                  'Your mobile session and unfinished checkout recovery key will be cleared. Check My orders on your next sign-in.',
                ) &&
                context.mounted) {
              await api.signOut();
            }
          },
          child: Text(tr(context, 'Sign out')),
        ),
      ] else
        FilledButton(
          onPressed: () => requireSignIn(context, api),
          child: Text(tr(context, 'Sign in')),
        ),
      heading(context, 'Language'),
      DropdownButtonFormField<String>(
        initialValue: locale.languageCode,
        items: const [
          DropdownMenuItem(value: 'en', child: Text('English')),
          DropdownMenuItem(value: 'hi', child: Text('हिन्दी')),
          DropdownMenuItem(value: 'mr', child: Text('मराठी')),
        ],
        onChanged: (v) {
          if (v != null) onLocale(Locale(v));
        },
        decoration: InputDecoration(labelText: tr(context, 'Language')),
      ),
      const SizedBox(height: 20),
      const Text(
        'Version 0.9.0 · Development preview. Some detailed screens and server messages remain in English.',
      ),
    ],
  );
}

class Discovery extends StatefulWidget {
  const Discovery({
    super.key,
    required this.api,
    required this.cityId,
    required this.cityList,
    required this.selectCity,
    this.type = 'all',
  });
  final MobileApi api;
  final String cityId, type;
  final List<Json> cityList;
  final ValueChanged<String> selectCity;
  @override
  State<Discovery> createState() => _DiscoveryState();
}

class _DiscoveryState extends State<Discovery> {
  final search = TextEditingController();
  late Future<Json> future;
  int page = 0;
  String query = '';
  @override
  void initState() {
    super.initState();
    future = fetch();
  }

  @override
  void dispose() {
    search.dispose();
    super.dispose();
  }

  Future<Json> fetch() async {
    final results = object(
      await widget.api.request(
        'GET',
        '/search',
        auth: false,
        query: {
          'q': query,
          'cityId': widget.cityId,
          'type': widget.type,
          'page': '$page',
          'size': '20',
        },
      ),
    );
    if (widget.type == 'all') {
      try {
        results['notice'] = object(
          await widget.api.request('GET', '/platform/notice', auth: false),
        );
      } catch (_) {}
    }
    return results;
  }

  void reload({bool reset = false}) {
    setState(() {
      if (reset) {
        page = 0;
        query = search.text.trim();
      }
      future = fetch();
    });
  }

  Widget group(String label, List<Json> rows, Widget Function(Json) tile) =>
      Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          heading(context, label),
          if (rows.isEmpty) const EmptyPanel(),
          ...rows.map(tile),
        ],
      );
  @override
  Widget build(BuildContext context) => FutureBuilder<Json>(
    future: future,
    builder: (context, s) {
      final api = widget.api;
      final data = s.connectionState == ConnectionState.done && !s.hasError
          ? s.data
          : null;
      final businesses = data == null ? <Json>[] : records(data['businesses']);
      final products = data == null ? <Json>[] : records(data['products']);
      final services = data == null ? <Json>[] : records(data['services']);
      final jobs = data == null ? <Json>[] : records(data['jobs']);
      final hasNext = [
        businesses,
        products,
        services,
        jobs,
      ].any((rows) => rows.length >= 20);
      return PageBody(
        children: [
          if (widget.type == 'all')
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                color: brandGreen,
                borderRadius: BorderRadius.circular(20),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  const Text(
                    'DEGLOOR ONE',
                    style: TextStyle(
                      color: Colors.white70,
                      fontWeight: FontWeight.bold,
                      letterSpacing: 2,
                    ),
                  ),
                  const SizedBox(height: 10),
                  Text(
                    tr(context, 'Everything local. One app.'),
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 27,
                      fontWeight: FontWeight.w800,
                    ),
                  ),
                  const SizedBox(height: 8),
                  const Text(
                    'Shop nearby, book services and find local opportunities.',
                    style: TextStyle(color: Colors.white),
                  ),
                ],
              ),
            )
          else
            heading(context, widget.type == 'service' ? 'Services' : 'Jobs'),
          const SizedBox(height: 14),
          DropdownButtonFormField<String>(
            initialValue: widget.cityId,
            decoration: const InputDecoration(
              labelText: 'City',
              prefixIcon: Icon(Icons.location_on_outlined),
            ),
            items: [
              for (final city in widget.cityList)
                DropdownMenuItem(
                  value: text(city, 'id'),
                  child: Text(text(city, 'name')),
                ),
            ],
            onChanged: (v) {
              if (v != null) widget.selectCity(v);
            },
          ),
          const SizedBox(height: 12),
          TextField(
            controller: search,
            maxLength: 150,
            textInputAction: TextInputAction.search,
            onSubmitted: (_) => reload(reset: true),
            decoration: InputDecoration(
              labelText: 'What do you need?',
              counterText: '',
              suffixIcon: IconButton(
                onPressed: () => reload(reset: true),
                icon: const Icon(Icons.search),
                tooltip: 'Search',
              ),
            ),
          ),
          if (data?['notice'] is Map &&
              text(object(data!['notice']), 'publicNotice').isNotEmpty)
            Card(
              child: ListTile(
                leading: const Icon(Icons.info_outline),
                title: Text(text(object(data['notice']), 'publicNotice')),
              ),
            ),
          if (widget.type == 'all') ...[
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
                  query: {'cityId': widget.cityId},
                  tile: (c, o, r) => Card(
                    child: ListTile(
                      title: Text(text(o, 'title')),
                      subtitle: Text(
                        '${text(o, 'businessName')}\n${text(o, 'description')}',
                      ),
                      onTap: () => openPage(
                        c,
                        BusinessPage(api: api, id: text(o, 'businessId')),
                      ),
                    ),
                  ),
                ),
              ),
            ),
            LinkTile(
              icon: Icons.star_outline,
              label: 'Featured listings',
              subtitle: 'Clearly labelled placements',
              onTap: () => openPage(
                context,
                PagedPage(
                  title: 'Featured listings',
                  api: api,
                  endpoint: '/featured',
                  auth: false,
                  query: {'cityId': widget.cityId},
                  tile: (c, o, r) => Card(
                    child: ListTile(
                      title: Text(
                        text(o, 'productName', text(o, 'businessName')),
                      ),
                      subtitle: const Text('Featured placement'),
                      onTap: () => openPage(
                        c,
                        BusinessPage(api: api, id: text(o, 'businessId')),
                      ),
                    ),
                  ),
                ),
              ),
            ),
          ],
          if (s.connectionState != ConnectionState.done)
            const Center(
              child: Padding(
                padding: EdgeInsets.all(24),
                child: CircularProgressIndicator(),
              ),
            )
          else if (s.hasError)
            ErrorPanel(s.error!, () => reload())
          else ...[
            if (widget.type == 'all') ...[
              group(
                'Local businesses',
                businesses,
                (b) => Card(
                  child: ListTile(
                    leading: const Icon(
                      Icons.storefront_outlined,
                      color: brandGreen,
                    ),
                    title: Text(text(b, 'name')),
                    subtitle: Text(
                      '${text(b, 'category')} · ${text(b, 'area')}',
                    ),
                    trailing: b['isDemo'] == true
                        ? const Text('Demo')
                        : const Icon(
                            Icons.verified_outlined,
                            color: brandGreen,
                            semanticLabel: 'Platform approved',
                          ),
                    onTap: () => openPage(
                      context,
                      BusinessPage(api: api, id: text(b, 'id')),
                    ),
                  ),
                ),
              ),
              group(
                'Products',
                products,
                (p) => ProductTile(api: api, product: p),
              ),
            ],
            if (widget.type != 'job')
              group(
                'Services',
                services,
                (p) => Card(
                  child: ListTile(
                    leading: const Icon(
                      Icons.handyman_outlined,
                      color: brandGreen,
                    ),
                    title: Text(text(p, 'name')),
                    subtitle: Text(
                      '${text(p, 'area')} · ${p['available'] == true ? 'Available' : 'Unavailable'}',
                    ),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: () => openPage(
                      context,
                      ProviderPage(api: api, id: text(p, 'id')),
                    ),
                  ),
                ),
              ),
            if (widget.type != 'service')
              group(
                'Jobs',
                jobs,
                (j) => Card(
                  child: ListTile(
                    leading: const Icon(Icons.work_outline, color: brandGreen),
                    title: Text(text(j, 'title')),
                    subtitle: Text(
                      '${text(j, 'employerName')} · ${human(j['employmentType'])}',
                    ),
                    onTap: () => openPage(
                      context,
                      JobDetail(api: api, id: text(j, 'id')),
                    ),
                  ),
                ),
              ),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                OutlinedButton(
                  onPressed: page == 0
                      ? null
                      : () {
                          page--;
                          reload();
                        },
                  child: Text(tr(context, 'Previous')),
                ),
                Text('${page + 1}'),
                OutlinedButton(
                  onPressed: hasNext
                      ? () {
                          page++;
                          reload();
                        }
                      : null,
                  child: Text(tr(context, 'Next')),
                ),
              ],
            ),
          ],
        ],
      );
    },
  );
}
