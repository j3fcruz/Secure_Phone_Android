# PatronHubDevs Secure Phone

**A privacy-first, offline-only Android dialer built with Kotlin and modern Android technologies.**

PatronHubDevs Secure Phone is a native Android application designed to provide a modern calling experience with locally managed data protection, encrypted application storage, and privacy-focused architecture.

Developed by **PatronHubDevs IT Services**, the project prioritizes local data ownership, cryptographic protection, minimal permissions, and independence from cloud-based services.

---

## Project Status

**Development Stage:** Source Complete — Android Build Verification Pending

The security core has passed 123 JVM tests. However, the Android application layer has not yet been compiled or executed on a physical device.

See [`docs/BUILD_STATUS.md`](docs/BUILD_STATUS.md) for the complete verification report and outstanding work.

## Core Principles

- **Offline-First:** Application functionality is designed to operate without internet connectivity.
- **Privacy by Design:** No user accounts, advertising, analytics, or telemetry.
- **Local Data Protection:** Application-private sensitive records are protected using authenticated encryption.
- **Secure Key Management:** Android Keystore integration for cryptographic key protection.
- **Native Android Integration:** Real cellular calling through Android Telecom APIs.
- **Minimal Connectivity:** No Android `INTERNET` permission.
- **Transparent Security:** Documented security boundaries, limitations, and verification status.

## Technology Stack

| Component | Technology |
|---|---|
| Programming Language | Kotlin |
| User Interface | Jetpack Compose |
| Design System | Material 3 |
| Architecture | Clean Architecture + MVVM |
| Dependency Injection | Hilt |
| Local Database | Room |
| Encryption | AES-256-GCM |
| Key Management | Android Keystore |
| Authentication | PIN + BiometricPrompt |
| Telephony | Android Telecom |
| Build System | Gradle Kotlin DSL |

## Security Architecture

Secure Phone uses application-level encryption and Android platform security facilities to protect private application data.

### Cryptographic Protection

- AES-256-GCM authenticated encryption.
- Android Keystore integration.
- Per-field encryption for protected application records.
- Cryptographic key versioning.
- Authentication tag verification.
- Secure local data handling.

### Application Access Protection

- PIN-based application locking.
- Biometric authentication integration.
- Authentication throttling.
- Protected application interfaces.
- Sensitive screen protection.

### Offline Privacy

The application is designed without:

- Internet connectivity permission.
- Cloud synchronization.
- Remote user accounts.
- Advertising frameworks.
- Analytics and tracking SDKs.
- External telemetry services.

## Calling Architecture

Secure Phone integrates with Android's native telephony framework through Android Telecom.

The intended functionality includes:

- Dial pad and number entry.
- Incoming and outgoing call interfaces.
- Active call controls.
- Call history.
- Contact integration.
- Favorites.
- Call blocking.

Actual calling capabilities depend on Android Telecom integration, required permissions, system roles, and device compatibility.

## Data Protection Boundaries

Security claims are intentionally limited to what the implementation provides.

**Application-private call history**

Secure Phone encrypts its own application-managed call history. This does not automatically encrypt records maintained by Android's system CallLog provider.

**PIN authentication**

The application PIN currently protects access to the application interface. It is not itself the encryption key for the stored data.

**Device compromise**

Rooted devices, compromised operating systems, privileged malware, and other operating-system-level attacks are outside the current security guarantees.

For detailed information, see [`docs/SECURITY.md`](docs/SECURITY.md) and [`docs/THREAT_MODEL.md`](docs/THREAT_MODEL.md).

## Project Documentation

The project includes dedicated technical and security documentation.

| Document | Description |
|---|---|
| `docs/SECURITY.md` | Security architecture and guarantees |
| `docs/THREAT_MODEL.md` | Threat model and attack boundaries |
| `docs/ENCRYPTION_DESIGN.md` | Cryptographic implementation |
| `docs/ARCHITECTURE.md` | Application architecture |
| `docs/PERMISSIONS.md` | Android permissions and justification |
| `docs/TESTING.md` | Testing strategy and coverage |
| `docs/BUILD.md` | Build instructions |
| `docs/PRIVACY_POLICY.md` | Privacy practices |
| `docs/DECISION_LOG.md` | Engineering decisions |
| `docs/BUILD_STATUS.md` | Build and verification status |
| `PROJECT_STATE.md` | Current development progress |

## Build Instructions

Development environment:

- Android Studio
- Compatible JDK
- Android SDK
- Gradle wrapper included in the project

To build the debug application on Windows:

```powershell
gradlew.bat clean
gradlew.bat test
gradlew.bat assembleDebug
```

To build on Linux or macOS:

```bash
./gradlew clean
./gradlew test
./gradlew assembleDebug
```

The generated debug APK is expected at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

**Important:** These are the build commands, not evidence of a successful Android build. Consult `docs/BUILD_STATUS.md` before treating the project as build-verified.

## Testing and Verification

The security core has undergone JVM-level testing.

| Verification | Status |
|---|---|
| Security core JVM tests | PASS — 123/123 |
| Policy mutation checks | PASS — 8 scenarios |
| XML well-formedness | PASS — 21 files |
| Android Kotlin parsing | PASS — syntax only |
| Android Gradle compilation | NOT VERIFIED |
| Android instrumentation tests | NOT RUN |
| Room database integration | NOT VERIFIED |
| APK generation | NOT VERIFIED |
| Physical device testing | NOT VERIFIED |
| Real cellular calling | NOT VERIFIED |
| Offline merged-manifest audit | NOT VERIFIED |

The JVM tests were executed using a JUnit API shim. An authoritative Gradle test run using the actual project dependencies remains outstanding.

See `docs/BUILD_STATUS.md` for verification details.

## Development Priorities

The remaining engineering work is focused on:

1. Android Gradle dependency resolution and compilation.
2. Android application startup verification.
3. Room database and encryption integration.
4. Merged-manifest and offline-policy verification.
5. Android Telecom integration.
6. Physical device testing.
7. Release build validation.

## Privacy Commitment

PatronHubDevs Secure Phone is designed around a simple principle:

**Private application data should remain under the user's local control.**

The project does not intentionally depend on cloud accounts, advertising networks, or analytics infrastructure.

Its security guarantees and known limitations are documented openly rather than overstated.

## License

See the repository's `LICENSE` file for licensing terms.

## Developer

**PatronHubDevs IT Services**

Official organization: https://github.com/j3fcruz

---

*PatronHubDevs Secure Phone — Privacy. Security. Local Control.*
