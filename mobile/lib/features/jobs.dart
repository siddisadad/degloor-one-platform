// Keep the established Flutter Material API until the separate material package is adopted.
// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import '../core/api.dart';
import '../core/ui.dart';
import 'account.dart';
import 'workspaces.dart';

Future<void> seekerProfile(BuildContext context, MobileApi api) async {
  try {
    final data = await optionalProfile(api, '/job-seeker/me') ?? {};
    final list = await cities(api);
    if (!context.mounted) return;
    await openPage(
      context,
      EditForm(
        title: 'Private job seeker profile',
        description:
            'This profile is private. Applying to a vacancy shares a snapshot with that employer only after your explicit consent.',
        fields: [
          FieldSpec(
            'name',
            'Name',
            initial: text(data, 'name', text(api.session!.user, 'displayName')),
            max: 100,
          ),
          FieldSpec(
            'cityId',
            'City',
            initial: text(
              data,
              'cityId',
              list.length == 1 ? text(list.first, 'id') : '',
            ),
            options: optionsFor(list),
          ),
          FieldSpec(
            'phone',
            'Mobile',
            initial: text(data, 'phone'),
            max: 10,
            keyboard: TextInputType.phone,
            validator: (v) => RegExp(r'^[6-9][0-9]{9}$').hasMatch(v)
                ? null
                : 'Enter 10 digits starting 6–9',
          ),
          FieldSpec(
            'skills',
            'Skills',
            initial: text(data, 'skills'),
            max: 500,
            lines: 2,
          ),
          FieldSpec(
            'education',
            'Education',
            initial: text(data, 'education'),
            max: 250,
          ),
          FieldSpec(
            'experienceYears',
            'Years of experience',
            initial: text(data, 'experienceYears', '0'),
            keyboard: TextInputType.number,
            validator: (v) =>
                int.tryParse(v) != null &&
                    int.parse(v) >= 0 &&
                    int.parse(v) <= 60
                ? null
                : 'Enter 0–60',
          ),
          FieldSpec(
            'summary',
            'Summary (optional)',
            initial: text(data, 'summary'),
            max: 1500,
            lines: 3,
            required: false,
          ),
          FieldSpec(
            'alertsEnabled',
            'Opt in to local job alerts',
            initial: text(data, 'alertsEnabled', 'false'),
            checkbox: true,
          ),
          FieldSpec(
            'alertCategory',
            'Alert category (blank = any)',
            initial: text(data, 'alertCategory'),
            required: false,
            max: 80,
          ),
        ],
        save: (v) async {
          await api.request(
            'PUT',
            '/job-seeker/me',
            body: {
              ...v,
              'experienceYears': int.parse(v['experienceYears'] as String),
            },
          );
          await api.refreshUser();
          return true;
        },
      ),
    );
  } catch (e) {
    if (context.mounted) message(context, e);
  }
}

class JobDetail extends StatelessWidget {
  const JobDetail({super.key, required this.api, required this.id});
  final MobileApi api;
  final String id;
  @override
  Widget build(BuildContext context) => ActionPage<Json>(
    title: 'Job details',
    load: () async =>
        object(await api.request('GET', '/jobs/$id', auth: false)),
    builder: (context, j, reload) => PageBody(
      children: [
        heading(
          context,
          text(j, 'title'),
          '${text(j, 'employerName')} · ${text(j, 'area')}',
        ),
        Text(human(j['employmentType'])),
        Text(
          j['salaryMin'] == null
              ? 'Salary not specified'
              : '${money(j['salaryMin'])} – ${money(j['salaryMax'])} / month',
        ),
        Text(
          'Apply by ${text(j, 'applyBy')} · ${text(j, 'remainingVacancies')} openings',
        ),
        heading(context, 'Description'),
        Text(text(j, 'description')),
        heading(context, 'Requirements'),
        Text(text(j, 'requirements')),
        FilledButton(
          onPressed: () async {
            if (!await requireSignIn(context, api) || !context.mounted) return;
            try {
              final profile = await optionalProfile(api, '/job-seeker/me');
              if (!context.mounted) return;
              if (profile == null) {
                await seekerProfile(context, api);
                if (!context.mounted) return;
                final after = await optionalProfile(api, '/job-seeker/me');
                if (after == null || !context.mounted) return;
              }
              final result = await openPage(
                context,
                EditForm(
                  title: 'Apply for this job',
                  description:
                      'By consenting, you share your current name, phone, city, skills, education, experience, summary and cover note with the employer. Withdrawal hides the platform snapshot from the employer but cannot undo prior disclosure.',
                  fields: const [
                    FieldSpec(
                      'coverNote',
                      'Cover note (optional)',
                      max: 1000,
                      lines: 4,
                      required: false,
                    ),
                    FieldSpec(
                      'consent',
                      'I consent to sharing my profile with this employer',
                      checkbox: true,
                      initial: 'false',
                    ),
                  ],
                  save: (v) {
                    if (v['consent'] != true) {
                      throw const ApiException(
                        400,
                        'Explicit consent is required.',
                      );
                    }
                    return api.request(
                      'POST',
                      '/jobs/$id/applications',
                      body: v,
                    );
                  },
                ),
              );
              if (result != null && context.mounted) {
                message(
                  context,
                  'Application submitted. Track it in My applications.',
                );
              }
            } catch (e) {
              if (context.mounted) message(context, e);
            }
          },
          child: const Text('Apply'),
        ),
      ],
    ),
  );
}

class ApplicationsPage extends StatelessWidget {
  const ApplicationsPage({super.key, required this.api});
  final MobileApi api;
  @override
  Widget build(BuildContext context) => PagedPage(
    title: 'My applications',
    api: api,
    endpoint: '/job-applications',
    tile: (context, a, reload) => Card(
      child: ListTile(
        title: Text(text(a, 'jobTitle')),
        subtitle: Text(text(a, 'employerName')),
        trailing: StatusPill(a['status']),
        onTap: () async {
          await openPage(
            context,
            ActionPage<Json>(
              title: 'Application details',
              load: () async => object(
                await api.request('GET', '/job-applications/${text(a, 'id')}'),
              ),
              builder: (context, d, r) => PageBody(
                children: [
                  heading(
                    context,
                    text(d, 'jobTitle'),
                    text(d, 'employerName'),
                  ),
                  StatusPill(d['status']),
                  Text(text(d, 'coverNote')),
                  for (final h in records(d['history']))
                    ListTile(
                      title: Text(human(h['status'])),
                      subtitle: Text(localDate(h['at'])),
                    ),
                  if ([
                    'APPLIED',
                    'SHORTLISTED',
                    'INTERVIEW',
                  ].contains(d['status']))
                    OutlinedButton(
                      onPressed: () async {
                        if (await confirm(
                              context,
                              'Withdraw application?',
                              'You cannot apply to the same vacancy again. Prior disclosure cannot be undone.',
                              action: 'Withdraw',
                            ) &&
                            context.mounted) {
                          await act(
                            context,
                            () => api.request(
                              'POST',
                              '/job-applications/${text(d, 'id')}/status',
                              body: {'status': 'WITHDRAWN'},
                            ),
                            r,
                          );
                        }
                      },
                      child: const Text('Withdraw'),
                    ),
                ],
              ),
            ),
          );
          if (context.mounted) reload();
        },
      ),
    ),
  );
}
