import { createCipheriv, createDecipheriv, createHash, randomBytes } from 'node:crypto';

type Bytes = Uint8Array<ArrayBuffer>;

export function deriveKey(secret: string): Buffer {
  return createHash('sha256').update(secret).digest();
}

/** AES-256-GCM encryption stored as iv(12) || tag(16) || ciphertext. */
export function encryptBuffer(value: Bytes | Buffer | string, secret: string): Bytes {
  const iv = randomBytes(12);
  const cipher = createCipheriv('aes-256-gcm', deriveKey(secret), iv);
  const input = typeof value === 'string' ? Buffer.from(value, 'utf8') : value;
  const encrypted = Buffer.concat([cipher.update(input), cipher.final()]);
  const tag = cipher.getAuthTag();
  return new Uint8Array(Buffer.concat([iv, tag, encrypted]));
}

export function decryptBuffer(value: Bytes | Buffer, secret: string): Bytes {
  if (value.length < 28) throw new Error('Encrypted payload is malformed');
  const iv = value.subarray(0, 12);
  const tag = value.subarray(12, 28);
  const data = value.subarray(28);
  const decipher = createDecipheriv('aes-256-gcm', deriveKey(secret), iv);
  decipher.setAuthTag(tag);
  return new Uint8Array(Buffer.concat([decipher.update(data), decipher.final()]));
}

export function decryptText(value: Bytes | Buffer, secret: string): string {
  return Buffer.from(decryptBuffer(value, secret)).toString('utf8');
}
