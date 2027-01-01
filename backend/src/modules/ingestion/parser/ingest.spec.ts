// Fixture tests for the notification/email parser ported from
// testing/harness-extract/test/ingest.test.ts and extended for TDD Section 6.
import { describe, expect, it } from 'vitest';
import { extractFinancialValue } from './extract';
import { ingestEmail, ingestNotification } from './ingest';

const POST_TIME = '2026-12-17T11:20:05Z';

describe('notification ingestion', () => {
  it('auto-posts bank expense with amount, direction and merchant', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      title: 'BCA',
      text: 'Pembayaran Rp25.000 di WARUNG PADANG berhasil. Saldo Rp1.275.000',
      postTime: POST_TIME,
    });
    expect(result.status).toBe('POSTED');
    expect(result.extraction?.amountMinor).toBe(25000);
    expect(result.extraction?.direction).toBe('EXPENSE');
    expect(result.extraction?.merchant).toBe('WARUNG PADANG');
    expect(result.extraction?.currency).toBe('IDR');
    expect(result.extraction?.occurredAt?.getTime()).toBe(Date.parse(POST_TIME));
  });

  it('auto-posts e-wallet payment', () => {
    const result = ingestNotification({
      packageName: 'com.gojek.gopay',
      text: 'Transaksi berhasil. Rp15.500 ke TOKO SIAP. Saldo Rp340.500',
      postTime: POST_TIME,
    });
    expect(result.status).toBe('POSTED');
    expect(result.extraction?.amountMinor).toBe(15500);
    expect(result.extraction?.merchant).toBe('TOKO SIAP');
  });

  it('allows newer bank and e-wallet packages', () => {
    const livin = ingestNotification({
      packageName: 'id.bmri.livin',
      text: 'Pembayaran Rp50.000 di INDOMARET berhasil. Saldo Rp1.200.000',
      postTime: POST_TIME,
    });
    expect(livin.status).toBe('POSTED');
    expect(livin.extraction?.amountMinor).toBe(50000);

    const dana = ingestNotification({
      packageName: 'id.dana',
      text: 'Pembayaran Rp12.000 di KOPI KENANGAN berhasil',
      postTime: POST_TIME,
    });
    expect(dana.status).toBe('POSTED');

    const shopeePay = ingestNotification({
      packageName: 'com.shopeepay.id',
      text: 'Transaksi berhasil. Rp35.000 ke ALFAMART. Saldo Rp90.000',
      postTime: POST_TIME,
    });
    expect(shopeePay.status).toBe('POSTED');
    expect(shopeePay.extraction?.amountMinor).toBe(35000);
  });

  it('detects income', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'Gaji masuk Rp5.000.000 dari PT ABADI',
      postTime: POST_TIME,
    });
    expect(result.status).toBe('POSTED');
    expect(result.extraction?.direction).toBe('INCOME');
    expect(result.extraction?.amountMinor).toBe(5000000);
  });

  it('turns cash withdrawal into a transfer draft, never auto-posted expense', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'Penarikan tunai Rp200.000 berhasil di ATM BCA',
      postTime: POST_TIME,
    });
    expect(result.extraction?.direction).toBe('TRANSFER');
    expect(result.extraction?.amountMinor).toBe(200000);
    expect(result.status).toBe('PENDING_REVIEW');
    expect(result.reason).toBe('TRANSFER_DESTINATION_UNCONFIRMED');
  });

  it('routes notifications without amount to review', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'Transaksi di WARUNG PADANG berhasil',
      postTime: POST_TIME,
    });
    expect(result.status).toBe('PENDING_REVIEW');
    expect(result.extraction?.amountMinor).toBeNull();
  });

  it('keeps conflicting direction keywords in review', () => {
    const result = ingestNotification({
      packageName: 'com.gojek.gopay',
      text: 'Cashback Rp2.000 untuk pembayaran Rp50.000 di TOKO XYZ',
      postTime: POST_TIME,
    });
    expect(result.extraction?.direction).toBeNull();
    expect(result.status).toBe('PENDING_REVIEW');
  });

  it('rejects non-financial notifications', () => {
    const result = ingestNotification({
      packageName: 'com.bca',
      text: 'INFO: cek aplikasi myBCA untuk promo terbaru',
      postTime: POST_TIME,
    });
    expect(result.status).toBe('REJECTED');
    expect(result.reason).toBe('NO_FINANCIAL_CONTENT');
  });

  it('captures real GoPay notification and email wording', () => {
    const outgoing = ingestNotification({
      packageName: 'com.gojek.gopay',
      title: 'GoPay',
      text: 'Kamu berhasil membayar Rp25.000 di WARUNG PADANG. Saldo GoPay Rp340.500',
      postTime: POST_TIME,
    });
    expect(outgoing.status).toBe('POSTED');
    expect(outgoing.extraction?.direction).toBe('EXPENSE');
    expect(outgoing.extraction?.amountMinor).toBe(25000);
    expect(outgoing.extraction?.merchant).toBe('WARUNG PADANG');

    const incoming = ingestNotification({
      packageName: 'com.gojek.gopay',
      title: 'GoPay',
      text: 'Kamu menerima Rp50.000 dari BUDI SANTOSO. Saldo GoPay Rp390.500',
      postTime: POST_TIME,
    });
    expect(incoming.status).toBe('POSTED');
    expect(incoming.extraction?.direction).toBe('INCOME');
    expect(incoming.extraction?.amountMinor).toBe(50000);
  });

  it('captures GoPay email receipts from gopay.com and gojek.com', () => {
    const gopay = ingestEmail({
      sender: 'no-reply@gopay.com',
      subject: 'Pembayaran GoPay berhasil',
      body: 'Kamu telah melakukan pembayaran sebesar IDR 75.000 di TOKO MAJU pada 18/12/2026.',
      receivedAt: POST_TIME,
    });
    expect(gopay.status).toBe('POSTED');
    expect(gopay.extraction?.amountMinor).toBe(75000);
    expect(gopay.extraction?.direction).toBe('EXPENSE');

    const gojek = ingestEmail({
      sender: 'noreply@gojek.com',
      subject: 'Top up GoPay berhasil',
      body: 'Top up GoPay sebesar Rp100.000 berhasil diproses.',
      receivedAt: POST_TIME,
    });
    expect(gojek.status).toBe('POSTED');
    expect(gojek.extraction?.amountMinor).toBe(100000);
    expect(gojek.extraction?.direction).toBe('INCOME');
  });

  it('records top-ups and incoming transfers into the connected wallet as income', () => {
    const topUp = ingestNotification({
      packageName: 'com.gojek.gopay',
      title: 'GoPay',
      text: 'Top up GoPay Rp100.000 berhasil. Saldo GoPay Rp250.000',
      postTime: POST_TIME,
    });
    expect(topUp.status).toBe('POSTED');
    expect(topUp.extraction?.direction).toBe('INCOME');
    expect(topUp.extraction?.amountMinor).toBe(100000);

    const isiSaldo = ingestNotification({
      packageName: 'id.dana',
      text: 'Isi saldo DANA Rp75.000 berhasil',
      postTime: POST_TIME,
    });
    expect(isiSaldo.extraction?.direction).toBe('INCOME');

    const incomingSelf = ingestNotification({
      packageName: 'com.gojek.gopay',
      title: 'GoPay',
      text: 'Budi mengirim Rp50.000 ke GoPay kamu. Saldo GoPay Rp390.500',
      postTime: POST_TIME,
    });
    expect(incomingSelf.status).toBe('POSTED');
    expect(incomingSelf.extraction?.direction).toBe('INCOME');
    expect(incomingSelf.extraction?.amountMinor).toBe(50000);

    const outgoing = ingestNotification({
      packageName: 'com.gojek.gopay',
      title: 'GoPay',
      text: 'Transfer Rp100.000 ke BUDI SANTOSO berhasil. Saldo GoPay Rp340.500',
      postTime: POST_TIME,
    });
    expect(outgoing.extraction?.direction).toBe('EXPENSE');
  });

  it('rejects notifications from unlisted packages', () => {
    const result = ingestNotification({
      packageName: 'com.whatsapp',
      text: 'Pembayaran Rp25.000 di WARUNG PADANG berhasil',
      postTime: POST_TIME,
    });
    expect(result.status).toBe('REJECTED');
    expect(result.reason).toBe('UNALLOWED_PACKAGE');
  });
});

describe('email ingestion', () => {
  it('auto-posts transaction email with parsed date', () => {
    const result = ingestEmail({
      sender: 'notifikasi@bca.co.id',
      subject: 'Bukti Transaksi',
      body: 'Pembayaran Rp78.000 di RESTO PADANG pada 17/12/2026 berhasil.',
      receivedAt: POST_TIME,
    });
    expect(result.status).toBe('POSTED');
    expect(result.extraction?.amountMinor).toBe(78000);
    expect(result.extraction?.direction).toBe('EXPENSE');
    expect(result.extraction?.merchant).toBe('RESTO PADANG');
    expect(result.extraction?.occurredAt?.toISOString().slice(0, 10)).toBe('2026-12-17');
  });

  it('allows subdomains of listed sender domains', () => {
    const result = ingestEmail({
      sender: 'noreply@notif.bankmandiri.co.id',
      subject: 'Transaksi Berhasil',
      body: 'Pembayaran Rp150.000 di TOKO ELEKTRONIK JAYA berhasil pada 17/12/2026.',
      receivedAt: POST_TIME,
    });
    expect(result.status).toBe('POSTED');
    expect(result.extraction?.amountMinor).toBe(150000);
  });

  it('ignores unknown senders', () => {
    const result = ingestEmail({
      sender: 'promo@tokopedia.com',
      subject: 'PROMO',
      body: 'Diskon 50% semua produk!',
    });
    expect(result.status).toBe('REJECTED');
    expect(result.reason).toBe('UNALLOWED_SENDER');
  });

  it('rejects allowed senders with non-financial content', () => {
    const result = ingestEmail({
      sender: 'news@bca.co.id',
      subject: 'Info Produk',
      body: 'Kenali fitur baru BCA kami.',
    });
    expect(result.status).toBe('REJECTED');
    expect(result.reason).toBe('NO_FINANCIAL_CONTENT');
  });
});

describe('value extraction edge cases', () => {
  it('reads Indonesian and spaced formats', () => {
    expect(extractFinancialValue('Transfer Rp 1.250.000 berhasil').amountMinor).toBe(1250000);
    expect(extractFinancialValue('Pembayaran Rp15.000,00 berhasil').amountMinor).toBe(15000);
  });

  it('does not treat percentages as amounts', () => {
    expect(extractFinancialValue('Diskon 50% untuk semua produk').amountMinor).toBeNull();
  });

  it('computes weighted aggregate confidence', () => {
    const extraction = extractFinancialValue(
      'Pembayaran Rp25.000 di WARUNG PADANG berhasil',
      { sourceKnown: true, occurredAt: new Date(POST_TIME) },
    );
    expect(extraction.aggregateConfidence).toBeGreaterThanOrEqual(0.85);
    expect(extraction.aggregateConfidence).toBeLessThanOrEqual(1);
  });
});
