# MD Business Manager — Windows 10 / Windows 11 Desktop Edition

यह **MD Business Manager** का आधिकारिक **Windows 10 / Windows 11 Desktop Companion** है। यह सीधे आपके Android ऐप के **Firebase Auth** और **Cloud Firestore Database** से जुड़ा हुआ है—यानी आप एक ही **Google Account** (या Email/Password) से मोबाइल और Windows PC/Laptop दोनों में Login कर सकते हैं और आपका पूरा डेटा (Businesses, Parties, Stock, Sale/Purchase Bills, Expenses, Bank/Cash, Reports) **Real-Time Sync** होता है।

---

## Option A: बिना कुछ Install किए GitHub से `.exe` Installer Download करें (सबसे आसान तरीका)

1. इस पूरे प्रोजेक्ट को अपने GitHub Repository में **Push / Upload** करें (AI Studio में **Export / Push to GitHub** विकल्प से सीधे हो जाता है)।
2. GitHub पर अपनी Repository खोलें -> ऊपर **Actions** टैब पर क्लिक करें।
3. **Build Windows EXE Installer** workflow चुनें -> **Run workflow** बटन दबाएँ (या `main` branch पर push होते ही यह अपने-आप शुरू हो जाता है)।
4. ~3–4 मिनट में Build पूरा होने पर नीचे **Artifacts** सेक्शन में **`MD-Business-Manager-Windows-EXE`** ZIP फाइल डाउनलोड करें।
5. ZIP को Extract करें। अंदर आपको दो फाइलें मिलेंगी:
   - `MD Business Manager-1.0.0-x64-nsis.exe` -> इसे डबल-क्लिक करके Windows 10/11 में अन्य सॉफ्टवेयर की तरह **Install / Uninstall** (Desktop Shortcut + Start Menu + Add/Remove Programs) कर सकते हैं।
   - `MD Business Manager-1.0.0-x64-portable.exe` -> बिना Install किए सीधे Pen Drive या किसी भी फोल्डर से चलाने के लिए।

---

## Option B: अपने Windows PC / Laptop पर सीधे `.exe` बनाएँ (1-Click)

1. अपने Windows 10 / 11 PC पर **Node.js 20 LTS** (<https://nodejs.org/>) इंस्टॉल करें।
2. AI Studio से प्रोजेक्ट की ZIP डाउनलोड करके Extract करें।
3. `windows-desktop` फोल्डर खोलें और **`BUILD_WINDOWS.bat`** पर डबल-क्लिक करें।
4. स्क्रिप्ट अपने-आप Dependencies डाउनलोड करेगी, Tests चलाएगी, और `windows-desktop\dist-installer\` के अंदर `.exe` Installer और Portable `.exe` बना देगी।

### MSIX Package (Microsoft Store / Enterprise Install) बनाने के लिए:
Windows PC पर `windows-desktop` फोल्डर में PowerShell/CMD खोलें और चलाएँ:
```powershell
npm run dist:win-msix
```

---

## Login और Sync से जुड़ी जरूरी जानकारी

- **Same Account Sync**: जिस **Google Account** से आपने Android मोबाइल ऐप में Login किया है, उसी Google Account से Windows ऐप में **"Continue with Google"** दबाकर Login करें।
- **Firebase Email Login (वैकल्पिक)**: यदि आप Email & Password login इस्तेमाल करना चाहते हैं, तो Firebase Console (`gen-lang-client-0077585065`) -> *Authentication -> Sign-in method* में **Email/Password** provider enable होना चाहिए। Google Sign-In पहले से सक्रिय है और `localhost` से सीधे काम करता है।
- **Offline Cache**: Windows Desktop ऐप में Firestore IndexedDB Persistence सक्षम है, इसलिए इंटरनेट कटने पर भी डेटा सुरक्षित रहता है और ऑनलाइन होते ही मोबाइल से Sync हो जाता है।
