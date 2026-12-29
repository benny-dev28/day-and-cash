import { initializeApp } from 'firebase/app';
import { getAuth, onAuthStateChanged, signInWithEmailAndPassword, createUserWithEmailAndPassword, sendPasswordResetEmail, signOut, connectAuthEmulator } from 'firebase/auth';
import { initializeFirestore, persistentLocalCache, persistentMultipleTabManager, doc, collection, setDoc, updateDoc, deleteDoc, onSnapshot, connectFirestoreEmulator } from 'firebase/firestore';

export function open(cfg) {
  const app = initializeApp(cfg), auth = getAuth(app);
  const fs = initializeFirestore(app, { ignoreUndefinedProperties: true, localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }) });
  if (cfg.emulator) { connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true }); connectFirestoreEmulator(fs, '127.0.0.1', 8080); }
  /* data/users/<id>/lists/<name>/<doc> is kept at users/<id>/<name>/<doc> */
  const at = p => p.replace(/^data\/users\/([^/]+)\/lists\//, 'users/$1/');
  /* offline writes are queued on the device, so don't wait for the server */
  const soon = w => Promise.race([w, new Promise(r => setTimeout(r, 2500))]);
  const snap = s => ({ id: s.id, exists: s.exists(), data: () => s.data(), metadata: s.metadata });
  const opt = { includeMetadataChanges: true };
  return {
    onUser: f => onAuthStateChanged(auth, f),
    signIn: (e, p) => signInWithEmailAndPassword(auth, e, p),
    create: (e, p) => createUserWithEmailAndPassword(auth, e, p),
    reset: e => sendPasswordResetEmail(auth, e),
    signOut: () => signOut(auth),
    db: {
      doc: p => {
        const r = doc(fs, at(p));
        return { set: d => soon(setDoc(r, d)), update: d => soon(updateDoc(r, d)), delete: () => soon(deleteDoc(r)), onSnapshot: (n, e) => onSnapshot(r, opt, s => n(snap(s)), e) };
      },
      collection: c => ({ onSnapshot: (n, e) => onSnapshot(collection(fs, at(c)), opt, s => n({ docs: s.docs.map(snap), empty: s.empty, metadata: s.metadata }), e) })
    }
  };
}
