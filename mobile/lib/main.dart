import 'dart:convert';
import 'package:flutter/material.dart';
import 'package:http/http.dart' as http;

const apiBase = String.fromEnvironment('API_BASE', defaultValue: 'http://10.0.2.2:8080/api/v1');
void main() => runApp(const DegloorOne());
class DegloorOne extends StatelessWidget {
  const DegloorOne({super.key});
  @override Widget build(BuildContext context) => MaterialApp(
    title: 'Degloor One',
    theme: ThemeData(colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xff185841)), useMaterial3: true),
    home: const Discovery(),
  );
}
class Discovery extends StatefulWidget {
  const Discovery({super.key});
  @override State<Discovery> createState() => _DiscoveryState();
}
class _DiscoveryState extends State<Discovery> {
  final search = TextEditingController();
  List<dynamic> businesses = [];
  List<dynamic> products = [];
  String? error;
  bool loading = true;
  int requestId = 0;
  Future<void> fetch() async {
    final current = ++requestId;
    setState(() { loading = true; error = null; });
    try {
      final cityResponse = await http.get(Uri.parse('$apiBase/cities')).timeout(const Duration(seconds: 10));
      if (cityResponse.statusCode != 200) throw Exception('Unable to load city');
      final cities = jsonDecode(cityResponse.body) as List<dynamic>;
      if (cities.isEmpty) throw Exception('No supported cities');
      final uri = Uri.parse('$apiBase/search').replace(queryParameters: {'q': search.text.trim(), 'cityId': cities.first['id'] as String});
      final res = await http.get(uri).timeout(const Duration(seconds: 10));
      if (res.statusCode != 200) throw Exception('Unable to load listings');
      final data = jsonDecode(res.body) as Map<String, dynamic>;
      if (mounted && current == requestId) setState(() { businesses = data['businesses'] as List<dynamic>; products = data['products'] as List<dynamic>; loading = false; });
    } catch (_) {
      if (mounted && current == requestId) setState(() { error = 'Could not connect. Check the API and try again.'; businesses = []; products = []; loading = false; });
    }
  }
  @override void initState() { super.initState(); fetch(); }
  @override void dispose() { search.dispose(); super.dispose(); }
  @override Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('DEGLOOR ONE')),
    body: SafeArea(child: ListView(padding: const EdgeInsets.all(20), children: [
      Text('Everything local. One app.', style: Theme.of(context).textTheme.headlineMedium),
      const SizedBox(height: 8), const Text('Degloor, Maharashtra'), const SizedBox(height: 20),
      TextField(controller: search, textInputAction: TextInputAction.search, onSubmitted: (_) => fetch(), decoration: InputDecoration(labelText: 'What do you need?', border: const OutlineInputBorder(), suffixIcon: IconButton(onPressed: fetch, icon: const Icon(Icons.search), tooltip: 'Search'))),
      const SizedBox(height: 24),
      if (loading) const Center(child: CircularProgressIndicator()) else if (error != null) ...[Text(error!), FilledButton(onPressed: fetch, child: const Text('Retry'))] else ...[
        const Text('Local businesses', style: TextStyle(fontSize: 20, fontWeight: FontWeight.bold)),
        if (businesses.isEmpty) const Padding(padding: EdgeInsets.symmetric(vertical: 18),child: Text('No businesses found.')),
        ...businesses.map((b) => Card(child: ListTile(leading: const Icon(Icons.storefront), title: Text(b['name'] as String), subtitle: Text('${b['category']} · ${b['area']}\n${b['address']}'), trailing: const Icon(Icons.verified, semanticLabel: 'Verified business')))),
        const SizedBox(height: 20), const Text('Products', style: TextStyle(fontSize: 20,fontWeight: FontWeight.bold)),
        if (products.isEmpty) const Padding(padding: EdgeInsets.symmetric(vertical: 18),child: Text('No products found.')),
        ...products.map((p)=>Card(child:ListTile(title:Text(p['name'] as String),subtitle:Text(p['inStock']==true?'In stock':'Out of stock'),trailing:Text('₹${p['price']}')))),
      ],
    ])),
  );
}
