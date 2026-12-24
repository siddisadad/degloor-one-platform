# Customer mobile starter

The Dart source implements the initial public business/product discovery experience against the real API. Mobile authentication, ordering, services, profile and worker flows are not implemented yet.

Install Flutter SDK and Android Studio/Xcode. From this directory, generate native project files once with `flutter create --platforms=android,ios --org in.degloorone .` (retain the supplied `lib/main.dart` and `pubspec.yaml`; review generated diffs). Run `flutter pub get`, `flutter analyze`, then `flutter run --dart-define=API_BASE=http://10.0.2.2:8080/api/v1` for Android emulator. iOS simulator may use `http://localhost:8080/api/v1`. Real devices require an accessible developer host and HTTPS. If local HTTP is needed, permit it only in debug builds, not the release manifest. Commit generated platform projects after setup and review.
