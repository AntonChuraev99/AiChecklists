// FirestorePort on Cloud Firestore — the former Compose/wasm web app's `__firestore*` bridges (init.js), lifted with the
// same document → JSON conversion. Failures reject the Promise (Kotlin logs and reports them);
// listener errors go to `onError`.
import type { FirebaseApp } from 'firebase/app';
import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  getFirestore,
  onSnapshot,
  query,
  setDoc,
  where,
  writeBatch,
  type DocumentData,
  type Firestore,
  type QuerySnapshot,
} from 'firebase/firestore';
import { FirestorePort } from 'gisti-shared';

type Json = null | boolean | number | string | Json[] | { [key: string]: Json };

function isTimestamp(value: unknown): value is { toMillis(): number } {
  return typeof value === 'object' && value !== null && typeof (value as { toMillis?: unknown }).toMillis === 'function';
}

/**
 * A document's fields as plain JSON: Firestore Timestamps → epoch ms, nested objects in arrays
 * converted the same way (`_firestoreDocToJson`). Top-level nested maps pass through unchanged, as
 * in the former Compose/wasm web app's bridge.
 */
export function firestoreDocToJson(data: DocumentData | undefined | null): Record<string, Json> | null {
  if (!data) return null;
  const out: Record<string, Json> = {};
  for (const [key, value] of Object.entries(data)) {
    if (value === null || value === undefined) {
      out[key] = null;
    } else if (isTimestamp(value)) {
      out[key] = value.toMillis();
    } else if (Array.isArray(value)) {
      out[key] = value.map((item: unknown): Json => {
        if (isTimestamp(item)) return item.toMillis();
        if (item && typeof item === 'object') return firestoreDocToJson(item as DocumentData);
        return item as Json;
      });
    } else {
      out[key] = value as Json;
    }
  }
  return out;
}

function collectionJson(snap: QuerySnapshot): string {
  const docs: Record<string, Json>[] = [];
  snap.forEach((d) => {
    const fields = firestoreDocToJson(d.data());
    if (fields) docs.push({ ...fields, cloudId: d.id });
  });
  return JSON.stringify(docs);
}

function parseObject(dataJson: string, what: string): Record<string, unknown> {
  const data: unknown = JSON.parse(dataJson);
  if (data === null || typeof data !== 'object' || Array.isArray(data)) throw new Error(`${what}: data must be a JSON object`);
  return data as Record<string, unknown>;
}

export class FirebaseFirestorePort implements FirestorePort {
  readonly [FirestorePort.Symbol] = true as const;
  private readonly db: Firestore;

  constructor(app: FirebaseApp) {
    this.db = getFirestore(app);
  }

  // NOTE: updatedAt stays the client epoch-ms Long the Kotlin layer wrote — a serverTimestamp() here
  // reads back as 0 on Android and breaks the LWW sync (see init.js `__firestoreSetDoc`).
  async setDoc(collectionPath: string, docId: string, dataJson: string): Promise<void> {
    await setDoc(doc(this.db, collectionPath, docId), parseObject(dataJson, 'setDoc'));
  }

  async mergeDoc(collectionPath: string, docId: string, dataJson: string): Promise<void> {
    await setDoc(doc(this.db, collectionPath, docId), parseObject(dataJson, 'mergeDoc'), { merge: true });
  }

  async getDoc(collectionPath: string, docId: string): Promise<string | null> {
    const snap = await getDoc(doc(this.db, collectionPath, docId));
    return snap.exists() ? JSON.stringify(firestoreDocToJson(snap.data())) : null;
  }

  async getDocs(collectionPath: string): Promise<string> {
    return collectionJson(await getDocs(collection(this.db, collectionPath)));
  }

  async findDocIdByField(collectionPath: string, field: string, value: string): Promise<string | null> {
    const snap = await getDocs(query(collection(this.db, collectionPath), where(field, '==', value)));
    return snap.docs[0]?.id ?? null;
  }

  async deleteDoc(collectionPath: string, docId: string): Promise<void> {
    await deleteDoc(doc(this.db, collectionPath, docId));
  }

  async batchSet(operationsJson: string): Promise<void> {
    const operations = JSON.parse(operationsJson) as { collectionPath: string; docId: string; data: unknown }[];
    const batch = writeBatch(this.db);
    for (const op of operations) {
      const data = typeof op.data === 'string' ? parseObject(op.data, 'batchSet') : (op.data as Record<string, unknown>);
      batch.set(doc(this.db, op.collectionPath, op.docId), data);
    }
    await batch.commit();
  }

  onCollectionSnapshot(
    collectionPath: string,
    onNext: (collectionJson: string) => void,
    onError: (message: string) => void,
  ): () => void {
    return onSnapshot(
      collection(this.db, collectionPath),
      (snap) => onNext(collectionJson(snap)),
      (error) => onError(error.message),
    );
  }

  onDocSnapshot(
    collectionPath: string,
    docId: string,
    onNext: (docJson: string | null) => void,
    onError: (message: string) => void,
  ): () => void {
    return onSnapshot(
      doc(this.db, collectionPath, docId),
      (snap) => onNext(snap.exists() ? JSON.stringify(firestoreDocToJson(snap.data())) : null),
      (error) => onError(error.message),
    );
  }
}
