// Keep the established Flutter Material API until the separate material package is adopted.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'api.dart';

const brandGreen = Color(0xff176449);
const brandInk = Color(0xff142d28);
const canvas = Color(0xfff5f7f4);

String localDate(dynamic value) {
  final date = DateTime.tryParse('${value ?? ''}')?.toLocal();
  if (date == null) return '';
  return '${date.day.toString().padLeft(2, '0')}/${date.month.toString().padLeft(2, '0')}/${date.year}  ${date.hour.toString().padLeft(2, '0')}:${date.minute.toString().padLeft(2, '0')}';
}

const translations = <String, List<String>>{
  'Explore': ['खोजें', 'शोधा'],
  'Services': ['सेवाएँ', 'सेवा'],
  'Jobs': ['नौकरियाँ', 'नोकऱ्या'],
  'Cart': ['कार्ट', 'कार्ट'],
  'Account': ['खाता', 'खाते'],
  'Sign in': ['साइन इन', 'साइन इन'],
  'Sign out': ['साइन आउट', 'साइन आउट'],
  'Orders': ['ऑर्डर', 'ऑर्डर'],
  'Inbox': ['संदेश', 'संदेश'],
  'Language': ['भाषा', 'भाषा'],
  'Search': ['खोजें', 'शोधा'],
  'Refresh': ['रीफ्रेश', 'रिफ्रेश'],
  'Retry': ['फिर कोशिश करें', 'पुन्हा प्रयत्न करा'],
  'Everything local. One app.': [
    'सब कुछ स्थानीय। एक ऐप।',
    'सर्व काही स्थानिक. एक ॲप.',
  ],
  'Local businesses': ['स्थानीय व्यवसाय', 'स्थानिक व्यवसाय'],
  'Products': ['उत्पाद', 'उत्पादने'],
  'Offers': ['ऑफर', 'ऑफर'],
  'My account': ['मेरा खाता', 'माझे खाते'],
  'Saved addresses': ['सहेजे गए पते', 'जतन केलेले पत्ते'],
  'My orders': ['मेरे ऑर्डर', 'माझ्या ऑर्डर'],
  'Support': ['सहायता', 'मदत'],
  'Business workspace': ['व्यवसाय कार्यक्षेत्र', 'व्यवसाय कार्यक्षेत्र'],
  'Delivery workspace': ['डिलीवरी कार्यक्षेत्र', 'वितरण कार्यक्षेत्र'],
  'My applications': ['मेरे आवेदन', 'माझे अर्ज'],
  'My bookings': ['मेरी बुकिंग', 'माझी बुकिंग'],
  'No records found.': ['कोई रिकॉर्ड नहीं मिला।', 'नोंदी आढळल्या नाहीत.'],
  'Add to cart': ['कार्ट में डालें', 'कार्टमध्ये जोडा'],
  'Previous': ['पिछला', 'मागील'],
  'Next': ['अगला', 'पुढील'],
  'Save': ['सहेजें', 'जतन करा'],
  'Cancel': ['रद्द करें', 'रद्द करा'],
  'Please sign in first.': ['पहले साइन इन करें।', 'आधी साइन इन करा.'],
};

String tr(BuildContext context, String value) {
  final language = Localizations.localeOf(context).languageCode;
  final translated = translations[value];
  if (translated == null) return value;
  return language == 'hi'
      ? translated[0]
      : language == 'mr'
      ? translated[1]
      : value;
}

void message(BuildContext context, Object value) {
  ScaffoldMessenger.of(context).showSnackBar(
    SnackBar(
      behavior: SnackBarBehavior.floating,
      content: Text(
        value is ApiException ? value.toString() : value.toString(),
      ),
    ),
  );
}

Future<T?> openPage<T>(BuildContext context, Widget page) =>
    Navigator.of(context).push(MaterialPageRoute<T>(builder: (_) => page));

Widget heading(BuildContext context, String title, [String? subtitle]) =>
    Padding(
      padding: const EdgeInsets.only(top: 16, bottom: 10),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            tr(context, title),
            style: Theme.of(
              context,
            ).textTheme.titleLarge?.copyWith(fontWeight: FontWeight.w800),
          ),
          if (subtitle != null)
            Padding(
              padding: const EdgeInsets.only(top: 4),
              child: Text(subtitle),
            ),
        ],
      ),
    );

class PageBody extends StatelessWidget {
  const PageBody({super.key, required this.children});
  final List<Widget> children;
  @override
  Widget build(BuildContext context) => SafeArea(
    child: Center(
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 780),
        child: ListView(
          padding: const EdgeInsets.fromLTRB(18, 12, 18, 28),
          children: children,
        ),
      ),
    ),
  );
}

class ErrorPanel extends StatelessWidget {
  const ErrorPanel(this.error, this.retry, {super.key});
  final Object error;
  final VoidCallback retry;
  @override
  Widget build(BuildContext context) => Center(
    child: Padding(
      padding: const EdgeInsets.all(24),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(Icons.cloud_off_outlined, size: 44),
          const SizedBox(height: 12),
          Text(error.toString(), textAlign: TextAlign.center),
          const SizedBox(height: 12),
          OutlinedButton.icon(
            onPressed: retry,
            icon: const Icon(Icons.refresh),
            label: Text(tr(context, 'Retry')),
          ),
        ],
      ),
    ),
  );
}

class EmptyPanel extends StatelessWidget {
  const EmptyPanel({super.key, this.label = 'No records found.'});
  final String label;
  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.all(24),
    child: Column(
      children: [
        const Icon(Icons.inbox_outlined, size: 38, color: brandGreen),
        const SizedBox(height: 10),
        Text(tr(context, label), textAlign: TextAlign.center),
      ],
    ),
  );
}

class StatusPill extends StatelessWidget {
  const StatusPill(this.status, {super.key});
  final dynamic status;
  @override
  Widget build(BuildContext context) => Container(
    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
    decoration: BoxDecoration(
      color: const Color(0xffe3efe6),
      borderRadius: BorderRadius.circular(20),
    ),
    child: Text(
      human(status),
      style: const TextStyle(
        fontSize: 11,
        fontWeight: FontWeight.w700,
        color: brandGreen,
      ),
    ),
  );
}

class ActionPage<T> extends StatefulWidget {
  const ActionPage({
    super.key,
    required this.title,
    required this.load,
    required this.builder,
  });
  final String title;
  final Future<T> Function() load;
  final Widget Function(BuildContext, T, VoidCallback) builder;
  @override
  State<ActionPage<T>> createState() => _ActionPageState<T>();
}

class _ActionPageState<T> extends State<ActionPage<T>> {
  late Future<T> future;
  @override
  void initState() {
    super.initState();
    future = widget.load();
  }

  void reload() {
    if (mounted) setState(() => future = widget.load());
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(tr(context, widget.title)),
      actions: [
        IconButton(
          onPressed: reload,
          tooltip: tr(context, 'Refresh'),
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: FutureBuilder<T>(
      future: future,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) return ErrorPanel(snapshot.error!, reload);
        return widget.builder(context, snapshot.data as T, reload);
      },
    ),
  );
}

class PagedPage extends StatefulWidget {
  const PagedPage({
    super.key,
    required this.title,
    required this.api,
    required this.endpoint,
    required this.tile,
    this.query = const {},
    this.auth = true,
    this.actions = const [],
  });
  final String title;
  final MobileApi api;
  final String endpoint;
  final bool auth;
  final Map<String, String> query;
  final Widget Function(BuildContext, Json, VoidCallback) tile;
  final List<Widget> actions;
  @override
  State<PagedPage> createState() => _PagedPageState();
}

class _PagedPageState extends State<PagedPage> {
  int page = 0;
  late Future<List<Json>> future;
  Future<List<Json>> fetch() async => records(
    await widget.api.request(
      'GET',
      widget.endpoint,
      auth: widget.auth,
      query: {...widget.query, 'page': '$page', 'size': '20'},
    ),
  );
  @override
  void initState() {
    super.initState();
    future = fetch();
  }

  void reload() {
    if (mounted) setState(() => future = fetch());
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(
      title: Text(tr(context, widget.title)),
      actions: [
        ...widget.actions,
        IconButton(
          onPressed: reload,
          tooltip: tr(context, 'Refresh'),
          icon: const Icon(Icons.refresh),
        ),
      ],
    ),
    body: FutureBuilder<List<Json>>(
      future: future,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) return ErrorPanel(snapshot.error!, reload);
        final rows = snapshot.data!;
        return PageBody(
          children: [
            if (rows.isEmpty) const EmptyPanel(),
            ...rows.map((row) => widget.tile(context, row, reload)),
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
                  onPressed: rows.length < 20
                      ? null
                      : () {
                          page++;
                          reload();
                        },
                  child: Text(tr(context, 'Next')),
                ),
              ],
            ),
          ],
        );
      },
    ),
  );
}

class FieldSpec {
  const FieldSpec(
    this.key,
    this.label, {
    this.initial = '',
    this.required = true,
    this.max = 150,
    this.lines = 1,
    this.keyboard = TextInputType.text,
    this.options,
    this.checkbox = false,
    this.validator,
  });
  final String key, label, initial;
  final bool required, checkbox;
  final int max, lines;
  final TextInputType keyboard;
  final Map<String, String>? options;
  final String? Function(String)? validator;
}

/// Small reusable form; server-side validation always remains authoritative.
class EditForm extends StatefulWidget {
  const EditForm({
    super.key,
    required this.title,
    required this.fields,
    required this.save,
    this.description,
    this.button = 'Save',
  });
  final String title, button;
  final List<FieldSpec> fields;
  final Future<dynamic> Function(Json values) save;
  final String? description;
  @override
  State<EditForm> createState() => _EditFormState();
}

class _EditFormState extends State<EditForm> {
  final form = GlobalKey<FormState>();
  final controllers = <String, TextEditingController>{};
  final choices = <String, String>{};
  final checked = <String, bool>{};
  bool busy = false;
  String? error;
  @override
  void initState() {
    super.initState();
    for (final field in widget.fields) {
      if (field.checkbox) {
        checked[field.key] = field.initial == 'true';
      } else if (field.options != null) {
        choices[field.key] = field.options!.containsKey(field.initial)
            ? field.initial
            : '';
      } else {
        controllers[field.key] = TextEditingController(text: field.initial);
      }
    }
  }

  @override
  void dispose() {
    for (final c in controllers.values) {
      c.dispose();
    }
    super.dispose();
  }

  Future<void> submit() async {
    if (busy || !form.currentState!.validate()) return;
    setState(() {
      busy = true;
      error = null;
    });
    try {
      final result = await widget.save({
        for (final entry in controllers.entries)
          entry.key: entry.value.text.trim(),
        ...choices,
        ...checked,
      });
      if (mounted) Navigator.pop(context, result ?? true);
    } catch (e) {
      if (mounted) setState(() => error = e.toString());
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  String? validate(FieldSpec f, String? value) {
    if (f.required && (value == null || value.trim().isEmpty)) {
      return 'Required';
    }
    return f.validator?.call(value ?? '');
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: Text(tr(context, widget.title))),
    body: Form(
      key: form,
      child: PageBody(
        children: [
          if (widget.description != null)
            Padding(
              padding: const EdgeInsets.only(bottom: 14),
              child: Text(widget.description!),
            ),
          for (final f in widget.fields)
            Padding(
              padding: const EdgeInsets.only(bottom: 14),
              child: f.checkbox
                  ? CheckboxListTile(
                      contentPadding: EdgeInsets.zero,
                      title: Text(f.label),
                      value: checked[f.key],
                      onChanged: busy
                          ? null
                          : (v) => setState(() => checked[f.key] = v ?? false),
                    )
                  : f.options != null
                  ? DropdownButtonFormField<String>(
                      initialValue: choices[f.key]!.isEmpty
                          ? null
                          : choices[f.key],
                      isExpanded: true,
                      decoration: InputDecoration(labelText: f.label),
                      items: f.options!.entries
                          .map(
                            (e) => DropdownMenuItem(
                              value: e.key,
                              child: Text(
                                e.value,
                                overflow: TextOverflow.ellipsis,
                              ),
                            ),
                          )
                          .toList(),
                      onChanged: busy ? null : (v) => choices[f.key] = v ?? '',
                      validator: (v) => validate(f, v),
                    )
                  : TextFormField(
                      controller: controllers[f.key],
                      enabled: !busy,
                      maxLength: f.max,
                      maxLines: f.lines,
                      keyboardType: f.keyboard,
                      decoration: InputDecoration(
                        labelText: f.label,
                        counterText: '',
                      ),
                      validator: (v) => validate(f, v),
                    ),
            ),
          if (error != null)
            Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: Text(
                error!,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            ),
          FilledButton(
            onPressed: busy ? null : submit,
            child: busy
                ? const SizedBox(
                    width: 22,
                    height: 22,
                    child: CircularProgressIndicator(strokeWidth: 2),
                  )
                : Text(tr(context, widget.button)),
          ),
        ],
      ),
    ),
  );
}

Map<String, String> optionsFor(List<Json> rows, [String label = 'name']) => {
  for (final row in rows) text(row, 'id'): text(row, label),
};

Future<bool> confirm(
  BuildContext context,
  String title,
  String detail, {
  String action = 'Confirm',
}) async =>
    await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title),
        content: Text(detail),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: Text(tr(context, 'Cancel')),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(context, true),
            child: Text(action),
          ),
        ],
      ),
    ) ??
    false;

class LinkTile extends StatelessWidget {
  const LinkTile({
    super.key,
    required this.icon,
    required this.label,
    required this.onTap,
    this.subtitle,
  });
  final IconData icon;
  final String label;
  final String? subtitle;
  final VoidCallback onTap;
  @override
  Widget build(BuildContext context) => Card(
    child: ListTile(
      leading: Icon(icon, color: brandGreen),
      title: Text(tr(context, label)),
      subtitle: subtitle == null ? null : Text(subtitle!),
      trailing: const Icon(Icons.chevron_right),
      onTap: onTap,
    ),
  );
}
