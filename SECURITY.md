# Security

Please report a weakness in private: on GitHub, open the **Security** tab of this repository and choose **Report a vulnerability**. Do not open a public issue, and never send real logins.

Only the newest release gets fixes.

## What Airtime protects

- Logins on the TV are encrypted with a key in the Android Keystore. They do not appear in logs, error messages, web addresses or unprotected exports.
- Backups use AES-256-GCM, with a key made from the passphrase by PBKDF2-HMAC-SHA256 in 600,000 rounds.
- Phone setup encrypts with a key that is only in the code on the TV. A code works for one phone, for a short time, and the TV asks before it accepts anything.
- Certificate errors always stop a connection. There is no way to ignore them.
- The website runs only its own scripts, by a content security policy.

## What it cannot protect

- **Plain `http://` sources.** Many providers offer nothing else. Airtime marks them "Not encrypted".
- **Logins in the browser** are not encrypted in storage. The app warns about shared computers.
- **The phone setup page itself** comes over plain HTTP, because a TV cannot have a trusted certificate at home. Someone who already controls your home network could change that page.
