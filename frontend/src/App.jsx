import { useEffect, useMemo, useState } from 'react'

const money = (amount) => new Intl.NumberFormat('en-IN', {
  style: 'currency', currency: 'INR', minimumFractionDigits: 2,
}).format(amount ?? 0)

function App() {
  const [accounts, setAccounts] = useState([])
  const [type, setType] = useState('DEPOSIT')
  const [account, setAccount] = useState('')
  const [destination, setDestination] = useState('')
  const [amount, setAmount] = useState('')
  const [transactionId, setTransactionId] = useState(() => `TXN-${Date.now()}`)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [loadingAccounts, setLoadingAccounts] = useState(true)
  const [submitting, setSubmitting] = useState(false)

  const activeAccounts = useMemo(() => accounts.filter((item) => item.status === 'ACTIVE'), [accounts])

  async function loadAccounts() {
    setLoadingAccounts(true)
    setError('')
    try {
      const response = await fetch('/api/accounts')
      if (!response.ok) throw new Error('Could not load accounts. Is the backend running?')
      const data = await response.json()
      setAccounts(data)
      setAccount((current) => current || data.find((item) => item.status === 'ACTIVE')?.accountId || '')
      setDestination((current) => current || data.find((item) => item.status === 'ACTIVE')?.accountId || '')
    } catch (problem) {
      setError(problem.message)
    } finally {
      setLoadingAccounts(false)
    }
  }

  useEffect(() => { loadAccounts() }, [])

  async function submit(event) {
    event.preventDefault()
    setSubmitting(true)
    setResult(null)
    setError('')
    const payload = {
      transactionId: transactionId.trim(),
      type,
      amount: Number(amount).toFixed(2),
      sourceAccount: type === 'DEPOSIT' ? null : account,
      destinationAccount: type === 'WITHDRAWAL' ? null : (type === 'TRANSFER' ? destination : account),
    }
    try {
      const response = await fetch('/api/transactions', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      })
      const data = await response.json()
      if (!response.ok) throw new Error(data.message || 'Transaction could not be submitted.')
      setResult(data)
      setAmount('')
      setTransactionId(`TXN-${Date.now()}`)
      await loadAccounts()
    } catch (problem) {
      setError(problem.message)
    } finally {
      setSubmitting(false)
    }
  }

  const isTransfer = type === 'TRANSFER'
  const needsAccount = type !== 'DEPOSIT'

  return (
    <main className="page-shell">
      <header className="topbar">
        <a className="brand" href="#home" aria-label="Northstar Bank home">
          <span className="brand-mark">N</span><span>northstar<span className="brand-light"> bank</span></span>
        </a>
        <span className="environment"><i /> Local banking demo</span>
      </header>

      <section className="welcome">
        <div>
          <p className="eyebrow">TRANSACTION DESK</p>
          <h1>Move money with confidence.</h1>
          <p className="subhead">Create a deposit, withdrawal, or transfer. Your account balances update after the transaction is committed.</p>
        </div>
        <div className="secure-note"><span className="secure-icon">✓</span><span><b>Protected processing</b><small>PostgreSQL transactions &amp; row locks</small></span></div>
      </section>

      <section className="layout-grid">
        <div className="panel form-panel">
          <div className="panel-heading"><div><p className="eyebrow">NEW REQUEST</p><h2>Transaction details</h2></div><span className="step-chip">01 <span>/ 01</span></span></div>
          <div className="type-picker" role="group" aria-label="Transaction type">
            {['DEPOSIT', 'WITHDRAWAL', 'TRANSFER'].map((item) => (
              <button key={item} type="button" className={type === item ? 'type-option selected' : 'type-option'} onClick={() => { setType(item); setResult(null) }}>
                <span className="type-symbol">{item === 'DEPOSIT' ? '↓' : item === 'WITHDRAWAL' ? '↑' : '↗'}</span>{item[0] + item.slice(1).toLowerCase()}
              </button>
            ))}
          </div>

          <form onSubmit={submit}>
            {needsAccount && <label className="field"><span>{isTransfer ? 'From account' : 'Account'}</span>
              <select required value={account} onChange={(event) => setAccount(event.target.value)} disabled={loadingAccounts}>
                <option value="">{loadingAccounts ? 'Loading accounts…' : 'Select an account'}</option>
                {activeAccounts.map((item) => <option key={item.accountId} value={item.accountId}>{item.accountId} · {money(item.balance)}</option>)}
              </select>
            </label>}
            {isTransfer && <label className="field"><span>To account</span>
              <select required value={destination} onChange={(event) => setDestination(event.target.value)}>
                <option value="">Select destination</option>
                {activeAccounts.filter((item) => item.accountId !== account).map((item) => <option key={item.accountId} value={item.accountId}>{item.accountId} · {money(item.balance)}</option>)}
              </select>
            </label>}
            {type === 'DEPOSIT' && <label className="field"><span>Deposit into</span>
              <select required value={account} onChange={(event) => setAccount(event.target.value)} disabled={loadingAccounts}>
                <option value="">{loadingAccounts ? 'Loading accounts…' : 'Select an account'}</option>
                {activeAccounts.map((item) => <option key={item.accountId} value={item.accountId}>{item.accountId} · {money(item.balance)}</option>)}
              </select>
            </label>}
            <div className="form-row">
              <label className="field amount-field"><span>Amount</span><div className="amount-input"><span>₹</span><input required type="number" min="0.01" step="0.01" inputMode="decimal" placeholder="0.00" value={amount} onChange={(event) => setAmount(event.target.value)} /></div></label>
              <label className="field"><span>Transaction ID</span><input required maxLength="80" value={transactionId} onChange={(event) => setTransactionId(event.target.value)} /></label>
            </div>
            <div className="form-foot"><span>Amounts are in Indian rupees (INR)</span><button className="submit-button" disabled={submitting || loadingAccounts || activeAccounts.length === 0}>{submitting ? 'Processing…' : 'Submit transaction'} <span>→</span></button></div>
          </form>
          {error && <div className="notice error-notice" role="alert"><b>Unable to continue</b><span>{error}</span></div>}
          {result && <div className={result.status === 'SUCCESS' ? 'notice success-notice' : 'notice error-notice'} role="status"><b>{result.status === 'SUCCESS' ? 'Transaction completed' : `Transaction ${result.status.toLowerCase()}`}</b><span>{result.reason || `ID ${result.transactionId}`}{result.reasonCode ? ` · ${result.reasonCode}` : ''}</span></div>}
        </div>

        <aside className="panel accounts-panel">
          <div className="panel-heading"><div><p className="eyebrow">YOUR ACCOUNTS</p><h2>Account overview</h2></div><button className="refresh-button" type="button" onClick={loadAccounts} aria-label="Refresh accounts">↻</button></div>
          {loadingAccounts ? <div className="empty-state">Loading account balances…</div> : accounts.length === 0 ? <div className="empty-state">No accounts yet. Initialize the database and add sample data.</div> : <div className="account-list">
            {accounts.map((item) => <article className="account-card" key={item.accountId}>
              <div className="account-card-top"><span className="account-icon">{item.accountId.slice(-1)}</span><span className={item.status === 'ACTIVE' ? 'status-pill' : 'status-pill inactive'}><i />{item.status}</span></div>
              <span className="account-label">ACCOUNT NUMBER</span><b className="account-id">{item.accountId}</b>
              <div className="balance-line"><span>Available balance</span><b>{money(item.balance)}</b></div>
            </article>)}
          </div>}
          <div className="side-note"><span>i</span><p>Withdrawals and transfers are rejected when available funds are too low. Every result is recorded for audit.</p></div>
        </aside>
      </section>
      <footer>Northstar Bank <span>·</span> Local project interface <span>·</span> Java 17 / PostgreSQL</footer>
    </main>
  )
}

export default App
