import { describe, expect, it } from 'vitest';
import { DEFAULT_EMAIL_DOMAINS } from '../../common/catalog';
import { buildGmailSearchQuery, extractGmailMessageBody } from './gmail.helpers';

describe('Gmail helpers', () => {
  it('builds a query covering all supported domains', () => {
    const query = buildGmailSearchQuery();
    expect(query).toContain('from:(');
    expect(query).toContain('newer_than:30d');
    for (const domain of DEFAULT_EMAIL_DOMAINS) {
      expect(query).toContain(`@${domain}`);
    }
  });

  it('extracts nested text/plain parts recursively', () => {
    const plain = Buffer.from('Transaksi berhasil Rp15.500 ke TOKO SIAP').toString('base64url');
    const body = extractGmailMessageBody({
      snippet: 'fallback',
      payload: {
        mimeType: 'multipart/mixed',
        parts: [
          {
            mimeType: 'multipart/alternative',
            parts: [
              { mimeType: 'text/plain', body: { data: plain } },
              { mimeType: 'text/html', body: { data: Buffer.from('<b>html</b>').toString('base64url') } },
            ],
          },
        ],
      },
    });
    expect(body).toBe('Transaksi berhasil Rp15.500 ke TOKO SIAP');
  });

  it('falls back to converted HTML and then snippet', () => {
    const html = Buffer.from('<p>Pembayaran&nbsp;<b>Rp50.000</b> berhasil</p>').toString('base64url');
    expect(
      extractGmailMessageBody({
        payload: { mimeType: 'text/html', body: { data: html } },
      }),
    ).toBe('Pembayaran Rp50.000 berhasil');
    expect(extractGmailMessageBody({ snippet: 'snippet only' })).toBe('snippet only');
  });
});
