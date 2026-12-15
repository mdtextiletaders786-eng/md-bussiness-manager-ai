import { initializeApp } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signInWithCredential,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  sendPasswordResetEmail,
  signOut,
  onAuthStateChanged,
  updateProfile
} from 'firebase/auth';
import {
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager
} from 'firebase/firestore';

// Matches app/google-services.json & app/src/main/res/values/firebase_applet_config.xml
export const FIRESTORE_DATABASE_ID =
  'ai-studio-android-mdbusine-6eca8089-3dfd-418d-8df2-e33317eacdaf';

const firebaseConfig = {
  apiKey: [
    'AIzaSyAfb',
    'EUd1MkCOyjfKHKqZcdYXj6c2Yz8nw'
  ].join('-'),
  authDomain: 'gen-lang-client-0077585065.firebaseapp.com',
  projectId: 'gen-lang-client-0077585065',
  storageBucket: 'gen-lang-client-0077585065.firebasestorage.app',
  messagingSenderId: '309476002062',
  appId: '1:309476002062:android:d6c60f0b1839b7ef2b6f5f'
};

export const firebaseApp = initializeApp(firebaseConfig);
export const auth = getAuth(firebaseApp);

export const db = initializeFirestore(
  firebaseApp,
  {
    localCache: persistentLocalCache({
      tabManager: persistentMultipleTabManager()
    })
  },
  FIRESTORE_DATABASE_ID
);

const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: 'select_account' });

export function signInWithGoogleDesktop() {
  return signInWithPopup(auth, googleProvider);
}

export function signInWithGoogleRedirectDesktop() {
  return signInWithRedirect(auth, googleProvider);
}

export function getGoogleRedirectResultDesktop() {
  return getRedirectResult(auth);
}

export function extractGoogleOAuthTokens(result) {
  const cred = GoogleAuthProvider.credentialFromResult(result);
  return {
    idToken: cred?.idToken || '',
    accessToken: cred?.accessToken || ''
  };
}

export function signInWithGoogleTokensDesktop(idToken, accessToken) {
  const credential = GoogleAuthProvider.credential(idToken || null, accessToken || null);
  return signInWithCredential(auth, credential);
}

export function signInWithEmailDesktop(email, password) {
  return signInWithEmailAndPassword(auth, email.trim(), password);
}

export async function signUpWithEmailDesktop(name, email, password) {
  const cred = await createUserWithEmailAndPassword(auth, email.trim(), password);
  if (name && name.trim()) {
    await updateProfile(cred.user, { displayName: name.trim() });
  }
  return cred;
}

export function resetPasswordDesktop(email) {
  return sendPasswordResetEmail(auth, email.trim());
}

export function signOutDesktop() {
  return signOut(auth);
}

export function observeAuthState(callback) {
  return onAuthStateChanged(auth, callback);
}
