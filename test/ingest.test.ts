// Tests: reading a transaction value automatically from phone notifications and emails.
// Traces FR-022–025, FR-028–029, FR-031–033, FR-037; AC-05–08, AC-21; TDD §6.2/§6.4.
import { describe, test } from 'node:test';
import assert from 'node:assert/strict';
import { extractFinancialValue } from '../src/extract.ts';
import { ingestNotification, ingestEmail } from '../src/ingest.ts';

const POST_TIME = '2026-12-17T11:20:05Z';

describe('notification ingestion (FR-023/024, AC-05/08)', () => {
  test('bank expense notification auto-posts with amount, direction, merchant', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      title: 'BCA',
      text: 'Pembayaran Rp25.000 di WARUNG PADANG berhasil. Saldo Rp1.275.000',
      postTime: POST_TIME,
    });
    assert.equal(result.status, 'POSTED');
    assert.equal(result.extraction?.amountMinor, 25000);
    assert.equal(result.extraction?.direction, 'EXPENSE');
    assert.equal(result.extraction?.merchant, 'WARUNG PADANG');
    assert.equal(result.extraction?.currency, 'IDR');
    assert.equal(result.extraction?.occurredAt?.getTime(), Date.parse(POST_TIME));
  });

  test('e-wallet payment notification auto-posts', () => {
    const result = ingestNotification({
      packageName: 'com.gojek.gopay',
      text: 'Transaksi berhasil. Rp15.500 ke TOKO SIAP. Saldo Rp340.500',
      postTime: POST_TIME,
    });
    assert.equal(result.status, 'POSTED');
    assert.equal(result.extraction?.amountMinor, 15500);
    assert.equal(result.extraction?.merchant, 'TOKO SIAP');
  });

  test('newer bank and e-wallet packages are allowed: Livin, DANA, ShopeePay', () => {
    const livin = ingestNotification({
      packageName: 'id.bmri.livin',
      text: 'Pembayaran Rp50.000 di INDOMARET berhasil. Saldo Rp1.200.000',
      postTime: POST_TIME,
    });
    assert.equal(livin.status, 'POSTED');
    assert.equal(livin.extraction?.amountMinor, 50000);
    assert.equal(livin.extraction?.merchant, 'INDOMARET');

    const dana = ingestNotification({
      packageName: 'id.dana',
      text: 'Pembayaran Rp12.000 di KOPI KENANGAN berhasil',
      postTime: POST_TIME,
    });
    assert.equal(dana.status, 'POSTED');
    assert.equal(dana.extraction?.amountMinor, 12000);

    const shopeePay = ingestNotification({
      packageName: 'com.shopeepay.id',
      text: 'Transaksi berhasil. Rp35.000 ke ALFAMART. Saldo Rp90.000',
      postTime: POST_TIME,
    });
    assert.equal(shopeePay.status, 'POSTED');
    assert.equal(shopeePay.extraction?.amountMinor, 35000);
  });

  test('income notification is detected as INCOME', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'Gaji masuk Rp5.000.000 dari PT ABADI',
      postTime: POST_TIME,
    });
    assert.equal(result.status, 'POSTED');
    assert.equal(result.extraction?.direction, 'INCOME');
    assert.equal(result.extraction?.amountMinor, 5000000);
  });

  test('cash withdrawal becomes a transfer draft, never EXPENSE (TDD §6.2, AC-21)', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'Penarikan tunai Rp200.000 berhasil di ATM BCA',
      postTime: POST_TIME,
    });
    assert.equal(result.extraction?.direction, 'TRANSFER');
    assert.equal(result.extraction?.amountMinor, 200000);
    assert.equal(result.status, 'PENDING_REVIEW');
  });

  test('notification without amount goes to review, not auto-posted (FR-025/033, AC-07)', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'Transaksi di WARUNG PADANG berhasil',
      postTime: POST_TIME,
    });
    assert.equal(result.status, 'PENDING_REVIEW');
    assert.equal(result.extraction?.amountMinor, null);
  });

  test('conflicting direction keywords stay in review (FR-033)', () => {
    const result = ingestNotification({
      packageName: 'com.gojek.gopay',
      text: 'Cashback Rp2.000 untuk pembayaran Rp50.000 di TOKO XYZ',
      postTime: POST_TIME,
    });
    assert.equal(result.extraction?.direction, null);
    assert.equal(result.status, 'PENDING_REVIEW');
  });

  test('non-financial notification is rejected (FR-037)', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'INFO: cek aplikasi myBCA untuk promo terbaru',
      postTime: POST_TIME,
    });
    assert.equal(result.status, 'REJECTED');
    assert.equal(result.reason, 'NO_FINANCIAL_CONTENT');
  });

  test('notification from unauthorized app is discarded (FR-022)', () => {
    const result = ingestNotification({
      packageName: 'com.whatsapp',
      text: 'Pembayaran Rp25.000 di WARUNG PADANG berhasil',
      postTime: POST_TIME,
    });
    assert.equal(result.status, 'REJECTED');
    assert.equal(result.reason, 'UNALLOWED_PACKAGE');
  });
});

describe('email ingestion (FR-028/029, AC-06)', () => {
  test('transaction email auto-posts with parsed date', () => {
    const result = ingestEmail({
      sender: 'notifikasi@bca.co.id',
      subject: 'Bukti Transaksi',
      body: 'Pembayaran Rp78.000 di RESTO PADANG pada 17/12/2026 berhasil.',
      receivedAt: POST_TIME,
    });
    assert.equal(result.status, 'POSTED');
    assert.equal(result.extraction?.amountMinor, 78000);
    assert.equal(result.extraction?.direction, 'EXPENSE');
    assert.equal(result.extraction?.merchant, 'RESTO PADANG');
    assert.equal(result.extraction?.occurredAt?.toISOString().slice(0, 10), '2026-12-17');
  });

  test('email from newly allowed bank domain (incl. subdomain) auto-posts', () => {
    const result = ingestEmail({
      sender: 'noreply@notif.bankmandiri.co.id',
      subject: 'Transaksi Berhasil',
      body: 'Pembayaran Rp150.000 di TOKO ELEKTRONIK JAYA berhasil pada 17/12/2026.',
      receivedAt: POST_TIME,
    });
    assert.equal(result.status, 'POSTED');
    assert.equal(result.extraction?.amountMinor, 150000);
    assert.equal(result.extraction?.occurredAt?.toISOString().slice(0, 10), '2026-12-17');
  });

  test('email from unknown sender is not processed (FR-037)', () => {
    const result = ingestEmail({
      sender: 'promo@tokopedia.com',
      subject: 'PROMO',
      body: 'Diskon 50% semua produk!',
    });
    assert.equal(result.status, 'REJECTED');
    assert.equal(result.reason, 'UNALLOWED_SENDER');
  });

  test('allowed sender with non-financial body is rejected (FR-037)', () => {
    const result = ingestEmail({
      sender: 'news@bca.co.id',
      subject: 'Info Produk',
      body: 'Kenali fitur baru BCA kami.',
    });
    assert.equal(result.status, 'REJECTED');
    assert.equal(result.reason, 'NO_FINANCIAL_CONTENT');
  });
});

describe('value extraction edge cases (TDD §6.4)', () => {
  test('reads amounts in Indonesian and spaced formats', () => {
    assert.equal(extractFinancialValue('Transfer Rp 1.250.000 berhasil').amountMinor, 1250000);
    assert.equal(extractFinancialValue('Pembayaran Rp15.000,00 berhasil').amountMinor, 15000);
  });

  test('percentages are not amounts', () => {
    assert.equal(extractFinancialValue('Diskon 50% untuk semua produk').amountMinor, null);
  });

  test('aggregate confidence uses §6.4 weights and stays >= threshold for good fixtures', () => {
    const extraction = extractFinancialValue(
      'Pembayaran Rp25.000 di WARUNG PADANG berhasil',
      { sourceKnown: true, occurredAt: new Date(POST_TIME) },
    );
    assert.ok(extraction.aggregateConfidence >= 0.85);
    assert.ok(extraction.aggregateConfidence <= 1);
  });
});