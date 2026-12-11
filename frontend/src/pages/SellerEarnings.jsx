import { useCallback, useEffect, useState } from 'react';
import { Banknote, ChevronLeft, ChevronRight, Clock3, RefreshCw, ShieldAlert, Wallet } from 'lucide-react';
import SellerNav from '../components/seller/SellerNav';
import AlertBanner from '../components/common/AlertBanner';
import EmptyState from '../components/common/EmptyState';
import Loading from '../components/common/Loading';
import { fetchSellerFinanceSummary, fetchSellerLedger, fetchSellerPayouts } from '../services/financeService';
import { formatINR } from '../utils/formatCurrency';

const dateLabel = (value) => value ? new Intl.DateTimeFormat('en-IN', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';

export function SellerEarningsView({ summary, ledgerPage, payoutPage, loading = false, error = '', onRetry, onPageChange }) {
  const ledger = ledgerPage?.content || [];
  const payouts = payoutPage?.content || [];
  const cards = [
    ['Collected earnings', summary?.totalCollectedEarnings, 'Delivered, paid seller orders after commission.'],
    ['Pending', summary?.pendingEarnings, 'Payment, delivery, or shipment collection is incomplete.'],
    ['Held for review', summary?.heldEarnings, 'Held until an administrator resolves the payment review.'],
    ['Available', summary?.availableBalance, 'Eligible funds not reserved or paid.'],
    ['Reserved', summary?.reservedPayoutAmount, 'Committed to approved payouts.'],
    ['Paid out', summary?.totalPaidAmount, 'Manual transfers recorded by an administrator.'],
  ];
  return (
    <main className="space-y-6">
      <header className="flex flex-wrap items-end justify-between gap-4 border-b border-slate-200 pb-5">
        <div><p className="text-xs font-semibold uppercase tracking-wide text-brand-700">Seller finances</p><h1 className="mt-1 text-2xl font-bold text-slate-900 sm:text-3xl">Earnings & payouts</h1><p className="mt-1 max-w-2xl text-sm text-slate-600">Sales collected do not mean a payout has been sent. Earnings become available after payment, delivery, and any review hold is resolved.</p></div>
        <button onClick={onRetry} disabled={loading} className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-semibold text-slate-700 disabled:opacity-60"><RefreshCw className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`} />Refresh</button>
      </header>
      <SellerNav />
      {error && <AlertBanner variant="error" message={error} />}
      {loading && !summary ? <Loading label="Loading earnings and payout history..." /> : <>
        <section aria-label="Financial balances" className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {cards.map(([label, amount, detail], index) => <article key={label} className={`rounded-xl border p-4 ${index === 3 ? 'border-emerald-200 bg-emerald-50' : 'border-slate-200 bg-white'}`}><div className="flex items-center justify-between gap-2"><h2 className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</h2>{index === 3 ? <Wallet className="h-4 w-4 text-emerald-700" /> : index === 1 ? <Clock3 className="h-4 w-4 text-amber-700" /> : index === 2 ? <ShieldAlert className="h-4 w-4 text-rose-700" /> : <Banknote className="h-4 w-4 text-brand-700" />}</div><p className="mt-2 text-2xl font-bold text-slate-900">{formatINR(amount || 0)}</p><p className="mt-1 text-xs text-slate-500">{detail}</p></article>)}
        </section>
        <section className="rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="border-b border-slate-100 px-5 py-4"><h2 className="font-bold text-slate-900">Earnings ledger</h2><p className="mt-1 text-xs text-slate-500">Commission rate shown here is the rate saved on that seller order.</p></div>
          {ledger.length === 0 ? <div className="p-4"><EmptyState title="No ledger entries yet" description="Eligible earnings and payout events will appear here as they occur." icon={Banknote} /></div> : <div className="overflow-x-auto"><table className="min-w-full text-left text-sm"><thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr><th className="px-5 py-3">Date / source</th><th className="px-5 py-3">Seller order</th><th className="px-5 py-3">Commission</th><th className="px-5 py-3">Type</th><th className="px-5 py-3 text-right">Amount</th></tr></thead><tbody className="divide-y divide-slate-100">{ledger.map((entry) => <tr key={entry.id}><td className="px-5 py-3"><p className="font-medium text-slate-800">{dateLabel(entry.createdAt)}</p><p className="text-xs text-slate-500">{entry.sourceEvent}{entry.payoutReference ? ` · ${entry.payoutReference}` : ''}</p></td><td className="px-5 py-3 font-medium text-slate-700">{entry.sellerOrderNumber || '—'}</td><td className="px-5 py-3 text-slate-600">{entry.commissionRate != null ? `${entry.commissionRate}% (${formatINR(entry.commissionAmount)})` : '—'}</td><td className="px-5 py-3"><span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-700">{entry.type.replaceAll('_', ' ')}</span></td><td className={`px-5 py-3 text-right font-bold ${entry.amount < 0 ? 'text-rose-700' : 'text-emerald-700'}`}>{formatINR(entry.amount)}</td></tr>)}</tbody></table></div>}
          <Pager page={ledgerPage} onPageChange={onPageChange} kind="ledger" />
        </section>
        <section className="rounded-2xl border border-slate-200 bg-white shadow-sm"><div className="border-b border-slate-100 px-5 py-4"><h2 className="font-bold text-slate-900">Payout history</h2><p className="mt-1 text-xs text-slate-500">Payouts are created and processed by administrators.</p></div>{payouts.length === 0 ? <div className="p-4"><EmptyState title="No payouts yet" description="Administrator payout records will appear here." icon={Wallet} /></div> : <div className="overflow-x-auto"><table className="min-w-full text-left text-sm"><thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr><th className="px-5 py-3">Request</th><th className="px-5 py-3">Created</th><th className="px-5 py-3">Status</th><th className="px-5 py-3">Transfer details</th><th className="px-5 py-3 text-right">Amount</th></tr></thead><tbody className="divide-y divide-slate-100">{payouts.map((payout) => <tr key={payout.id}><td className="px-5 py-3 font-medium text-slate-800">{payout.requestReference}</td><td className="px-5 py-3 text-slate-600">{dateLabel(payout.createdAt)}</td><td className="px-5 py-3"><span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold">{payout.status}</span></td><td className="px-5 py-3 text-slate-600">{payout.transactionReference || 'Not paid'}{payout.paidAt ? <p className="text-xs">Paid {dateLabel(payout.paidAt)}</p> : null}{payout.rejectionReason ? <p className="text-xs text-rose-700">{payout.rejectionReason}</p> : null}</td><td className="px-5 py-3 text-right font-bold text-slate-900">{formatINR(payout.amount)}</td></tr>)}</tbody></table></div>}<Pager page={payoutPage} onPageChange={onPageChange} kind="payouts" /></section>
      </>}
    </main>
  );
}

function Pager({ page, onPageChange, kind }) {
  if (!page || page.totalPages <= 1) return null;
  return <div className="flex items-center justify-between border-t border-slate-100 px-5 py-3 text-sm"><span className="text-slate-500">Page {page.page + 1} of {page.totalPages} · {page.totalElements} {kind}</span><div className="flex gap-2"><button aria-label={`Previous ${kind} page`} disabled={page.first} onClick={() => onPageChange(kind, page.page - 1)} className="rounded-md border p-2 disabled:opacity-40"><ChevronLeft className="h-4 w-4" /></button><button aria-label={`Next ${kind} page`} disabled={page.last} onClick={() => onPageChange(kind, page.page + 1)} className="rounded-md border p-2 disabled:opacity-40"><ChevronRight className="h-4 w-4" /></button></div></div>;
}

export default function SellerEarnings() {
  const [summary, setSummary] = useState(null); const [ledgerPage, setLedgerPage] = useState(null); const [payoutPage, setPayoutPage] = useState(null);
  const [ledgerIndex, setLedgerIndex] = useState(0); const [payoutIndex, setPayoutIndex] = useState(0); const [loading, setLoading] = useState(true); const [error, setError] = useState('');
  const load = useCallback(async () => { setLoading(true); setError(''); try { const [nextSummary, ledger, payouts] = await Promise.all([fetchSellerFinanceSummary(), fetchSellerLedger({ page: ledgerIndex }), fetchSellerPayouts({ page: payoutIndex })]); setSummary(nextSummary); setLedgerPage(ledger); setPayoutPage(payouts); } catch (cause) { setError(cause.response?.data?.message || 'Unable to load seller financial information.'); } finally { setLoading(false); } }, [ledgerIndex, payoutIndex]);
  useEffect(() => { load(); }, [load]);
  const changePage = (kind, value) => kind === 'ledger' ? setLedgerIndex(value) : setPayoutIndex(value);
  return <SellerEarningsView summary={summary} ledgerPage={ledgerPage} payoutPage={payoutPage} loading={loading} error={error} onRetry={load} onPageChange={changePage} />;
}
