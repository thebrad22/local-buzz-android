/**
 * Single shared Firebase Admin SDK initialization point.
 *
 * Every function module must import its Firestore/Auth/Storage/Messaging
 * reference from here rather than calling `admin.initializeApp()` or
 * `getFirestore()` itself — that would risk double-initialization and
 * scatters the one place that needs to know about credentials.
 *
 * No service-account JSON is required: deployed functions use Application
 * Default Credentials automatically, and the Firebase Emulator Suite
 * provides its own local credentials when `FUNCTIONS_EMULATOR` is set.
 */
import { initializeApp, getApps, type App } from "firebase-admin/app";
import { getFirestore, type Firestore } from "firebase-admin/firestore";
import { getAuth, type Auth } from "firebase-admin/auth";
import { getStorage, type Storage } from "firebase-admin/storage";
import { getMessaging, type Messaging } from "firebase-admin/messaging";

function getOrCreateApp(): App {
  const existing = getApps();
  if (existing.length > 0 && existing[0]) {
    return existing[0];
  }
  return initializeApp();
}

export const firebaseApp: App = getOrCreateApp();

export const firestore: Firestore = getFirestore(firebaseApp);
export const auth: Auth = getAuth(firebaseApp);
export const storage: Storage = getStorage(firebaseApp);
export const messaging: Messaging = getMessaging(firebaseApp);
