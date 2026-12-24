import { randomUUID } from 'node:crypto';
import { v7 as uuidv7 } from 'uuid';

export function newId(): string {
  try {
    return uuidv7();
  } catch {
    return randomUUID();
  }
}
