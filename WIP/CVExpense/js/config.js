// ─────────────────────────────────────────────────────────────
//  Firebase config — paste the values from:
//  Firebase console → Project settings → Your apps → Web app → "SDK setup and configuration"
//  These values are NOT secrets (security comes from firestore.rules). See README.md.
// ─────────────────────────────────────────────────────────────
export const firebaseConfig = {
  apiKey: "AIzaSyC8PECO5SgF7LWWw_8RjETp9Cs8zFbaNhk",
  authDomain: "cv-expense-ef7de.firebaseapp.com",
  projectId: "cv-expense-ef7de",
  storageBucket: "cv-expense-ef7de.firebasestorage.app",
  messagingSenderId: "716772148254",
  appId: "1:716772148254:web:1bd78ce0167642393c5a0f",
};

export const isConfigured = () =>
  !!firebaseConfig.apiKey && !firebaseConfig.apiKey.startsWith("PASTE");
