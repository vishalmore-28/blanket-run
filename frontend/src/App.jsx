import React, { useEffect, useState } from 'react';

const API_BASE = (import.meta.env.VITE_API_BASE || '') + '/api';

const HERO_TEXT = 'Warmth, Delivered.';

function bundleImageFor(bundle, idx) {
  const title = (bundle.title || '').toLowerCase();
  if (title.includes('jacket') || title.includes('puffer') || title.includes('quilt')) {
    return '/images/bundle-jackets.jpg';
  }
  if (title.includes('thermal') || title.includes('fleece')) {
    return '/images/bundle-thermals.jpg';
  }
  if (idx % 3 === 1) return '/images/bundle-jackets.jpg';
  if (idx % 3 === 2) return '/images/bundle-thermals.jpg';
  return '/images/bundle-wool.jpg';
}

function initials(name) {
  if (!name) return 'BR';
  return name
    .split(/\s+/)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() || '')
    .join('');
}

export default function App() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [zoneTab, setZoneTab] = useState('ALL');
  const [bundleFilter, setBundleFilter] = useState('AVAILABLE');
  const [searchQuery, setSearchQuery] = useState('');
  const [expandedRunId, setExpandedRunId] = useState(null);
  const [bottomMode, setBottomMode] = useState('donate'); // 'donate' | 'volunteers' | 'admin' | 'lock' | 'audit'
  const [adminSummary, setAdminSummary] = useState(null);
  const [toast, setToast] = useState(null);

  // Modals
  const [editBundleModal, setEditBundleModal] = useState(null);
  const [editBundleForm, setEditBundleForm] = useState({
    title: '',
    blanketCount: 0,
    jacketCount: 0,
    thermalCount: 0,
    collectionPointId: 'cp-north'
  });
  const [addShelterModal, setAddShelterModal] = useState(false);
  const [newShelterForm, setNewShelterForm] = useState({
    name: '',
    zone: 'North Zone',
    contactPhone: '+91-98110-00000',
    blanketsNeeded: 25,
    jacketsNeeded: 10,
    urgency: 'HIGH',
    notes: ''
  });
  const [newVolunteer, setNewVolunteer] = useState({
    name: '',
    zone: 'North Zone',
    vehicleType: 'Two-Wheeler'
  });
  const [selectedVolunteerId, setSelectedVolunteerId] = useState('');
  const [claimModalBundle, setClaimModalBundle] = useState(null);
  const [claimForm, setClaimForm] = useState({
    volunteerName: 'Vishal More',
    shelterId: 'sh-yamuna',
    isSplit: false,
    claimBlankets: 8,
    claimJackets: 2
  });

  const [shelterModal, setShelterModal] = useState(null);
  const [shelterForm, setShelterForm] = useState({
    blanketsNeeded: 0,
    jacketsNeeded: 0,
    urgency: 'HIGH',
    notes: ''
  });

  const [newBundle, setNewBundle] = useState({
    collectionPointId: 'cp-north',
    title: '',
    blanketCount: 15,
    jacketCount: 5,
    thermalCount: 4
  });

  const [proofFiles, setProofFiles] = useState({});
  const [simBundleId, setSimBundleId] = useState('');
  const [simShelterId, setSimShelterId] = useState('sh-yamuna');
  const [simResult, setSimResult] = useState(null);
  const [simRunning, setSimRunning] = useState(false);

  const loadDashboard = async () => {
    try {
      const [res, adminRes] = await Promise.all([
        fetch(`${API_BASE}/dashboard`),
        fetch(`${API_BASE}/admin/summary`)
      ]);
      const json = await res.json();
      setData(json);
      if (adminRes.ok) {
        setAdminSummary(await adminRes.json());
      }
      const firstAvail = json.bundles?.find((b) => b.status === 'AVAILABLE');
      if (firstAvail && (!simBundleId || !json.bundles.some((b) => b.id === simBundleId && b.status === 'AVAILABLE'))) {
        setSimBundleId(firstAvail.id);
      }
      if (!selectedVolunteerId && json.volunteers?.length > 0) {
        setSelectedVolunteerId(json.volunteers[0].id);
      }
      if (!expandedRunId && json.claims?.length > 0) {
        const active = json.claims.find((c) => c.status !== 'DELIVERED' && c.status !== 'RELEASED');
        setExpandedRunId(active ? active.id : json.claims[0].id);
      }
    } catch {
      setToast({ type: 'conflict', text: 'Cannot reach backend on port 8080.' });
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadDashboard();
  }, []);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 5000);
    return () => clearTimeout(t);
  }, [toast]);

  const notify = (type, text) => setToast({ type, text });

  const openClaimModal = (bundle) => {
    const topRec = data?.recommendations?.find((r) => r.bundleId === bundle.id);
    setClaimForm({
      volunteerName: 'Vishal More',
      shelterId: topRec?.shelterId || data?.shelters?.[0]?.id || 'sh-yamuna',
      isSplit: false,
      claimBlankets: Math.min(8, bundle.blanketCount),
      claimJackets: Math.min(2, bundle.jacketCount)
    });
    setClaimModalBundle(bundle);
  };

  const submitClaim = async (e) => {
    e.preventDefault();
    const bundle = claimModalBundle;
    if (!bundle) return;

    const url = claimForm.isSplit ? `${API_BASE}/claims/split` : `${API_BASE}/claims`;
    const payload = claimForm.isSplit
      ? {
          bundleId: bundle.id,
          shelterId: claimForm.shelterId,
          volunteerName: claimForm.volunteerName,
          claimBlankets: Number(claimForm.claimBlankets),
          claimJackets: Number(claimForm.claimJackets),
          expectedVersion: bundle.version
        }
      : {
          bundleId: bundle.id,
          shelterId: claimForm.shelterId,
          volunteerName: claimForm.volunteerName,
          expectedVersion: bundle.version
        };

    const res = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    });
    const body = await res.json();

    if (res.status === 409) {
      setClaimModalBundle(null);
      notify('conflict', `Already claimed: ${body.message}`);
      loadDashboard();
      return;
    }
    if (!res.ok) {
      return notify('conflict', body.message || 'Could not claim bundle.');
    }

    setClaimModalBundle(null);
    setExpandedRunId(body.id);
    notify('success', `Claimed '${bundle.title}' for ${claimForm.volunteerName}.`);
    loadDashboard();
  };

  const handleAutoMatch = async () => {
    const res = await fetch(`${API_BASE}/dispatch/auto-match?volunteerName=Vishal%20More`, { method: 'POST' });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'No available match right now.');
    setExpandedRunId(body.id);
    notify('success', `Matched & assigned best bundle to ${body.volunteerName}!`);
    loadDashboard();
    document.getElementById('runs-section')?.scrollIntoView({ behavior: 'smooth' });
  };

  const handleCreateBundle = async (e) => {
    e.preventDefault();
    const res = await fetch(`${API_BASE}/bundles`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        ...newBundle,
        blanketCount: Number(newBundle.blanketCount),
        jacketCount: Number(newBundle.jacketCount),
        thermalCount: Number(newBundle.thermalCount)
      })
    });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Could not add bundle.');
    setNewBundle({ collectionPointId: 'cp-north', title: '', blanketCount: 15, jacketCount: 5, thermalCount: 4 });
    notify('success', `Added '${body.title}' to available stock.`);
    loadDashboard();
  };

  const openShelterEdit = (s) => {
    setShelterForm({
      blanketsNeeded: s.blanketsNeeded,
      jacketsNeeded: s.jacketsNeeded,
      urgency: s.urgency,
      notes: s.notes || ''
    });
    setShelterModal(s);
  };

  const submitShelterUpdate = async (overridePayload) => {
    if (!shelterModal) return;
    const payload = overridePayload || {
      blanketsNeeded: Number(shelterForm.blanketsNeeded),
      jacketsNeeded: Number(shelterForm.jacketsNeeded),
      urgency: shelterForm.urgency,
      notes: shelterForm.notes
    };
    const res = await fetch(`${API_BASE}/shelters/${shelterModal.id}/needs`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Update failed.');
    setShelterModal(null);
    notify('info', `Updated ${body.name}. Active runs checked for reroute alerts.`);
    loadDashboard();
  };

  const handleStartTransit = async (claimId) => {
    const res = await fetch(`${API_BASE}/claims/${claimId}/transit`, { method: 'POST' });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Failed.');
    notify('info', `${body.volunteerName} is now en route.`);
    loadDashboard();
  };

  const handleReroute = async (claimId, newShelterId) => {
    const res = await fetch(`${API_BASE}/claims/${claimId}/reroute`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ newShelterId })
    });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Reroute failed.');
    notify('success', `Rerouted ${body.volunteerName} cleanly!`);
    loadDashboard();
  };

  const handleDeliver = async (claimId) => {
    const file = proofFiles[claimId];
    if (!file) {
      return notify('conflict', 'Please attach a delivery proof image or PDF before marking Delivered.');
    }
    const fd = new FormData();
    fd.append('file', file);
    const res = await fetch(`${API_BASE}/claims/${claimId}/deliver`, { method: 'POST', body: fd });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Delivery failed.');
    notify('success', `Delivered with proof! Shelter fulfillment updated.`);
    loadDashboard();
  };

  const handleVerifyDelivery = async (claimId) => {
    const res = await fetch(`${API_BASE}/claims/${claimId}/verify?verifiedBy=Admin%20Coordinator`, { method: 'POST' });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Verification failed.');
    notify('success', `Admin verified delivery ${body.id}.`);
    loadDashboard();
  };

  const openEditBundle = (b) => {
    setEditBundleForm({
      title: b.title,
      blanketCount: b.blanketCount,
      jacketCount: b.jacketCount,
      thermalCount: b.thermalCount,
      collectionPointId: b.collectionPointId
    });
    setEditBundleModal(b);
  };

  const submitEditBundle = async (e) => {
    e.preventDefault();
    if (!editBundleModal) return;
    const res = await fetch(`${API_BASE}/bundles/${editBundleModal.id}`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        ...editBundleForm,
        blanketCount: Number(editBundleForm.blanketCount),
        jacketCount: Number(editBundleForm.jacketCount),
        thermalCount: Number(editBundleForm.thermalCount)
      })
    });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Update failed.');
    setEditBundleModal(null);
    notify('success', `Updated bundle '${body.title}'.`);
    loadDashboard();
  };

  const handleCancelBundle = async (bundle) => {
    const res = await fetch(`${API_BASE}/bundles/${bundle.id}`, { method: 'DELETE' });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Cancel failed.');
    notify('info', `Bundle '${bundle.title}' cancelled.`);
    loadDashboard();
  };

  const submitNewShelter = async (e) => {
    e.preventDefault();
    const res = await fetch(`${API_BASE}/shelters`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        ...newShelterForm,
        blanketsNeeded: Number(newShelterForm.blanketsNeeded),
        jacketsNeeded: Number(newShelterForm.jacketsNeeded)
      })
    });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Could not create shelter.');
    setAddShelterModal(false);
    setNewShelterForm({ name: '', zone: 'North Zone', contactPhone: '+91-98110-00000', blanketsNeeded: 25, jacketsNeeded: 10, urgency: 'HIGH', notes: '' });
    notify('success', `Registered shelter '${body.name}'.`);
    loadDashboard();
  };

  const submitRegisterVolunteer = async (e) => {
    e.preventDefault();
    const res = await fetch(`${API_BASE}/volunteers`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(newVolunteer)
    });
    const body = await res.json();
    if (!res.ok) return notify('conflict', body.message || 'Registration failed.');
    setSelectedVolunteerId(body.id);
    setNewVolunteer({ name: '', zone: 'North Zone', vehicleType: 'Two-Wheeler' });
    notify('success', `Registered volunteer '${body.name}'.`);
    loadDashboard();
  };

  const handleToggleVolunteerAvailability = async (volId, availability) => {
    const res = await fetch(`${API_BASE}/volunteers/${volId}/availability`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ availability })
    });
    if (!res.ok) return notify('conflict', 'Could not update availability.');
    notify('info', `Volunteer status set to ${availability}.`);
    loadDashboard();
  };

  const handleRelease = async (claimId) => {
    const res = await fetch(`${API_BASE}/claims/${claimId}/release`, { method: 'POST' });
    if (!res.ok) return notify('conflict', 'Could not release.');
    notify('info', `Bundle returned to available stock.`);
    loadDashboard();
  };

  const handleRunRaceSim = async () => {
    if (!simBundleId) return notify('conflict', 'Pick an available bundle first.');
    setSimRunning(true);
    setSimResult(null);
    try {
      const res = await fetch(
        `${API_BASE}/demo/simulate-race?bundleId=${encodeURIComponent(simBundleId)}&shelterId=${encodeURIComponent(simShelterId)}`,
        { method: 'POST' }
      );
      const body = await res.json();
      if (!res.ok) return notify('conflict', body.message || 'Failed.');
      setSimResult(body);
      notify('success', `1 volunteer won, ${body.conflictCount} blocked with HTTP 409.`);
      loadDashboard();
    } finally {
      setSimRunning(false);
    }
  };

  const handleResetDemo = async () => {
    const res = await fetch(`${API_BASE}/demo/reset`, { method: 'POST' });
    if (res.ok) {
      setSimResult(null);
      notify('info', 'Demo data reset.');
      loadDashboard();
    }
  };

  if (loading) {
    return <div className="section-wrap">Loading Blanket Run...</div>;
  }

  const pointsById = Object.fromEntries((data?.collectionPoints || []).map((p) => [p.id, p]));
  const sheltersById = Object.fromEntries((data?.shelters || []).map((s) => [s.id, s]));

  const q = searchQuery.trim().toLowerCase();
  const filteredBundles = (data?.bundles || []).filter((b) => {
    const cp = pointsById[b.collectionPointId];
    const zoneMatch = zoneTab === 'ALL' || (zoneTab === 'AVAILABLE' ? b.status === 'AVAILABLE' : cp?.zone === zoneTab);
    const statusMatch =
      bundleFilter === 'ALL' ||
      (bundleFilter === 'IN_PROGRESS'
        ? b.status === 'CLAIMED' || b.status === 'IN_TRANSIT' || b.status === 'RESERVED'
        : b.status === bundleFilter);
    const qMatch = !q || b.title.toLowerCase().includes(q) || cp?.name.toLowerCase().includes(q);
    return zoneMatch && statusMatch && qMatch;
  });

  const filteredShelters = (data?.shelters || []).filter((s) => {
    const zoneMatch = zoneTab === 'ALL' || zoneTab === 'AVAILABLE' || s.zone === zoneTab;
    const qMatch = !q || s.name.toLowerCase().includes(q) || s.zone.toLowerCase().includes(q);
    return zoneMatch && qMatch;
  });

  const availableBundles = (data?.bundles || []).filter((b) => b.status === 'AVAILABLE');
  const displayRuns = (data?.claims || []).slice(0, 4);

  return (
    <div>
      {/* Floating Pill Navbar (00:02 - 00:25) */}
      <div className="nav-anchor">
        <nav className="pill-nav">
          <a href="#top" className="nav-brand">
            Blanket Run
          </a>

          <div className="nav-center">
            <a href="#bundles-section" className="nav-link">Bundles</a>
            <a href="#shelters-section" className="nav-link">Shelters</a>
            <a href="#runs-section" className="nav-link">Active Runs</a>
            <a href="#tools-section" className="nav-link" onClick={() => setBottomMode('volunteers')}>Volunteers</a>
            <a href="#tools-section" className="nav-link" onClick={() => setBottomMode('admin')}>Admin</a>
            <a href="#tools-section" className="nav-link" onClick={() => setBottomMode('lock')}>Lock Test</a>
          </div>

          <div className="nav-cta">
            <button
              className="btn btn-soft"
              onClick={() => {
                setBottomMode('donate');
                document.getElementById('tools-section')?.scrollIntoView({ behavior: 'smooth' });
              }}
            >
              + Log Bundle
            </button>
          </div>
        </nav>
      </div>

      {/* Hero Section (00:01 - 00:08) */}
      <header id="top" className="hero-section">
        <div className="hero-sky-fade" />
        <div className="hero-inner">
          <h1 className="hero-headline" aria-label={HERO_TEXT}>
            {HERO_TEXT.split('').map((ch, idx) => (
              <span
                key={idx}
                className="hero-char"
                style={{ animationDelay: `${idx * 0.035}s` }}
              >
                {ch === ' ' ? '\u00A0' : ch}
              </span>
            ))}
          </h1>

          <div className="hero-search-box">
            <div className="hero-tabs">
              {[
                { id: 'ALL', label: 'All' },
                { id: 'AVAILABLE', label: 'Ready Stock' },
                { id: 'North Zone', label: 'North' },
                { id: 'Central Zone', label: 'Central' },
                { id: 'East Zone', label: 'East' }
              ].map((t) => (
                <button
                  key={t.id}
                  className={`hero-tab-btn ${zoneTab === t.id ? 'active' : ''}`}
                  onClick={() => setZoneTab(t.id)}
                >
                  {t.label}
                </button>
              ))}
            </div>

            <div className="hero-search-row">
              <input
                className="hero-input"
                placeholder="Search blankets, hubs, or night shelters..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
              />
              <button className="btn btn-blue" onClick={handleAutoMatch}>
                Auto-Match →
              </button>
            </div>
          </div>
        </div>
        <div className="hero-mist" />
      </header>

      {/* Trusted / Live Relief Strip (00:08) */}
      <div className="trust-strip">
        <div className="trust-label">
          Built on AWS · {data?.stats?.availableBundles ?? 0} bundles ready · {data?.stats?.activeRuns ?? 0} active runs · {data?.stats?.conflictsBlocked ?? 0} double-claims blocked
        </div>
        <div className="trust-items">
          <span>Amazon Corretto 17</span>
          <span>DynamoDB Lock Guard</span>
          <span>Amazon S3 Proofs</span>
          <span>Amazon SNS Alerts</span>
          <span>Spring Boot 3</span>
        </div>
      </div>

      {/* Section 1: Available Bundles (00:10 - 00:14) */}
      <section id="bundles-section" className="section-wrap">
        <h2 className="section-heading">
          {bundleFilter === 'AVAILABLE' ? 'Available Bundles' : 'Donation Bundles'}
        </h2>
        <p className="section-caption">Claim a winter pack or split what your vehicle can carry.</p>

        <div style={{ display: 'flex', justifyContent: 'center', marginBottom: 24 }}>
          <div className="mode-switch" style={{ marginBottom: 0 }}>
            {[
              { id: 'AVAILABLE', label: 'Available Only' },
              { id: 'IN_PROGRESS', label: 'In Progress' },
              { id: 'DELIVERED', label: 'Delivered' },
              { id: 'ALL', label: 'All' }
            ].map((f) => (
              <button
                key={f.id}
                className={`mode-btn ${bundleFilter === f.id ? 'active' : ''}`}
                onClick={() => setBundleFilter(f.id)}
              >
                {f.label}
              </button>
            ))}
          </div>
        </div>

        <div className="showcase-grid">
          {filteredBundles.map((bundle, idx) => {
            const cp = pointsById[bundle.collectionPointId];
            const target = sheltersById[bundle.targetShelterId];
            return (
              <article className="property-card" key={bundle.id}>
                <div className="property-media">
                  <img src={bundleImageFor(bundle, idx)} alt={bundle.title} />
                  <span className="media-pill">{bundle.status.replace('_', ' ')}</span>
                  <span className="media-lock">v{bundle.version}</span>
                </div>
                <div className="property-body">
                  <h3 className="property-title">{bundle.title}</h3>
                  <p className="property-sub">
                    {bundle.blanketCount} blankets · {bundle.jacketCount} jackets · {cp?.name || bundle.collectionPointId}
                  </p>
                  <div className="property-footer">
                    <span className="property-metric">
                      {bundle.blanketCount + bundle.jacketCount + bundle.thermalCount} items
                    </span>
                    {bundle.status === 'AVAILABLE' ? (
                      <div style={{ display: 'flex', gap: 6 }}>
                        <button className="btn btn-soft" style={{ padding: '8px 12px' }} onClick={() => openEditBundle(bundle)}>
                          Edit
                        </button>
                        <button className="btn btn-rose" style={{ padding: '8px 12px' }} onClick={() => handleCancelBundle(bundle)}>
                          Cancel
                        </button>
                        <button className="btn btn-outline" onClick={() => openClaimModal(bundle)}>
                          Claim Bundle
                        </button>
                      </div>
                    ) : (
                      <a href="#runs-section" className="btn btn-soft">
                        {target ? `To ${target.name.split(' ')[0]}` : bundle.status}
                      </a>
                    )}
                  </div>
                </div>
              </article>
            );
          })}
          {filteredBundles.length === 0 && (
            <div className="clean-card" style={{ gridColumn: '1 / -1', textAlign: 'center', color: 'var(--muted)' }}>
              No bundles match this filter. Switch filter tabs or log a new bundle below.
            </div>
          )}
        </div>
      </section>

      {/* Section 2: Collection Leads & Active Responders (00:15 - 00:16) */}
      <section className="section-wrap">
        <h2 className="section-heading">Top Responders</h2>
        <p className="section-caption">Volunteers keeping winter shelters stocked tonight.</p>

        <div className="spotlight-grid">
          {(data?.leaderboard || []).slice(0, 2).map((v) => (
            <div className="spotlight-card" key={v.volunteerName}>
              <div className="avatar-circle">{initials(v.volunteerName)}</div>
              <div className="property-title">{v.volunteerName}</div>
              <div className="property-sub" style={{ marginBottom: 8 }}>{v.badge}</div>
              <div className="card-meta" style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>
                {v.totalRuns} runs · {v.blanketsMoved} blankets &amp; {v.jacketsMoved} jackets moved
              </div>
            </div>
          ))}
          {(data?.leaderboard || []).length < 2 && (
            <div className="spotlight-card">
              <div className="avatar-circle">AS</div>
              <div className="property-title">Ananya Sharma</div>
              <div className="property-sub" style={{ marginBottom: 8 }}>North Campus Hub Lead</div>
              <div className="card-meta" style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>
                Coordinating pickups 07:00 – 22:00 IST
              </div>
            </div>
          )}
        </div>
      </section>

      {/* Section 3: Night Shelters Grid (00:17 - 00:18) */}
      <section id="shelters-section" className="section-wrap">
        <h2 className="section-heading">Night Shelters</h2>
        <p className="section-caption" style={{ marginBottom: 16 }}>
          Click any shelter to update its requirements. Shortages update automatically on delivery.
        </p>
        <div style={{ textAlign: 'center', marginBottom: 24 }}>
          <button className="btn btn-soft" onClick={() => setAddShelterModal(true)}>+ Add Shelter</button>
        </div>

        <div className="shelters-grid">
          {filteredShelters.map((s) => {
            const pct = s.blanketsNeeded > 0
              ? Math.min(100, Math.round((s.blanketsFulfilled / s.blanketsNeeded) * 100))
              : 100;
            return (
              <div className="shelter-tile" key={s.id} onClick={() => openShelterEdit(s)}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 6 }}>
                  <span style={{ fontSize: '0.75rem', color: 'var(--muted)' }}>{s.zone}</span>
                  <span className={`pill pill-${s.urgency}`}>{s.urgency}</span>
                </div>
                <div className="property-title" style={{ marginBottom: 4 }}>{s.name}</div>
                <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>
                  Required: {s.blanketsNeeded}B / {s.jacketsNeeded}J · Stock: {s.blanketsFulfilled}B
                </div>
                <div style={{ fontSize: '0.82rem', fontWeight: 600, color: 'var(--ink)', marginTop: 2 }}>
                  Remaining shortage: {s.remainingBlanketsNeeded} blankets · {s.remainingJacketsNeeded} jackets
                </div>
                <div className="progress-track">
                  <div className={`progress-fill ${s.urgency === 'CRITICAL' ? 'critical' : ''}`} style={{ width: `${pct}%` }} />
                </div>
                <div style={{ fontSize: '0.78rem', color: 'var(--blue)', fontWeight: 500 }}>
                  Update need →
                </div>
              </div>
            );
          })}
        </div>
      </section>

      {/* Section 4: 01 | Expanded | 03 Accordion Runs (00:22 - 00:24) */}
      <section id="runs-section" className="section-wrap">
        <h2 className="section-heading">Active Runs</h2>
        <p className="section-caption">Select any numbered card to track delivery, reroute mid-way, or upload proof.</p>

        <div className="accordion-row">
          {displayRuns.map((claim, idx) => {
            const shelter = sheltersById[claim.shelterId];
            const isReroute = claim.status === 'REROUTE_SUGGESTED';
            const isExpanded = expandedRunId === claim.id || (isReroute && expandedRunId === null);
            const isActive = claim.status === 'CLAIMED' || claim.status === 'IN_TRANSIT' || isReroute;
            const stepPct = claim.status === 'DELIVERED' ? 100 : claim.status === 'IN_TRANSIT' || isReroute ? 55 : 15;

            return (
              <div
                key={claim.id}
                className={`accordion-card ${isExpanded ? 'expanded' : ''} ${isReroute ? 'reroute-flag' : ''}`}
                onClick={() => !isExpanded && setExpandedRunId(claim.id)}
              >
                {!isExpanded ? (
                  <div className="accordion-collapsed">
                    <span className="run-num">{String(idx + 1).padStart(2, '0')}</span>
                    <span className={`pill pill-${claim.status}`} style={{ fontSize: '0.68rem' }}>
                      {claim.status === 'REROUTE_SUGGESTED' ? 'ALERT' : claim.status.replace('_', ' ')}
                    </span>
                    <div className="mini-avatar">{initials(claim.volunteerName)}</div>
                  </div>
                ) : (
                  <div>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 10 }}>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
                        <div className="mini-avatar">{initials(claim.volunteerName)}</div>
                        <div>
                          <div className="property-title">{claim.volunteerName}</div>
                          <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>
                            {claim.blanketsCount} blankets · {claim.jacketsCount} jackets → <strong>{shelter?.name || claim.shelterId}</strong>
                          </div>
                        </div>
                      </div>
                      <span className={`pill pill-${claim.status}`}>{claim.status.replace('_', ' ')}</span>
                    </div>

                    {claim.status !== 'RELEASED' && (
                      <div className="stepper">
                        <span className="step-label done">1. Claimed</span>
                        <div className="step-bar">
                          <div className="step-bar-fill" style={{ width: `${stepPct}%` }} />
                        </div>
                        <span className={`step-label ${claim.status === 'DELIVERED' ? 'done' : claim.status !== 'CLAIMED' ? 'active' : ''}`}>
                          2. En Route
                        </span>
                        <div className="step-bar">
                          <div className="step-bar-fill" style={{ width: claim.status === 'DELIVERED' ? '100%' : '0%' }} />
                        </div>
                        <span className={`step-label ${claim.status === 'DELIVERED' ? 'done' : ''}`}>3. Delivered</span>
                      </div>
                    )}

                    {isReroute && (
                      <div className="reroute-banner">
                        <span><strong>Mid-route alert:</strong> {claim.alertReason}</span>
                        {claim.suggestedShelterId && (
                          <button className="btn btn-dark" onClick={() => handleReroute(claim.id, claim.suggestedShelterId)}>
                            Reroute to {claim.suggestedShelterName}
                          </button>
                        )}
                      </div>
                    )}

                    {isActive && (
                      <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center', marginTop: 14 }}>
                        {claim.status === 'CLAIMED' && (
                          <button className="btn btn-blue" onClick={() => handleStartTransit(claim.id)}>
                            Start Pickup
                          </button>
                        )}
                        {(claim.status === 'IN_TRANSIT' || claim.status === 'REROUTE_SUGGESTED') && (
                          <>
                            <input
                              type="file"
                              accept="image/jpeg,image/png,image/webp,application/pdf"
                              onChange={(e) => setProofFiles({ ...proofFiles, [claim.id]: e.target.files?.[0] || null })}
                              style={{ fontSize: '0.78rem', maxWidth: 195 }}
                            />
                            <button className="btn btn-dark" onClick={() => handleDeliver(claim.id)}>
                              Mark Delivered (Proof Required)
                            </button>
                          </>
                        )}
                        <button className="btn btn-rose" onClick={() => handleRelease(claim.id)}>
                          Release
                        </button>
                      </div>
                    )}

                    {claim.proofKey && (
                      <div style={{ marginTop: 12, fontSize: '0.82rem', display: 'flex', gap: 10, alignItems: 'center', flexWrap: 'wrap' }}>
                        <span>
                          Proof:{' '}
                          <a href={`${API_BASE}/proofs/${claim.proofKey}`} target="_blank" rel="noreferrer" style={{ color: 'var(--blue)' }}>
                            {claim.proofFilename || claim.proofKey}
                          </a>
                        </span>
                        {claim.status === 'DELIVERED' && (
                          claim.verifiedByAdmin ? (
                            <span className="pill pill-AVAILABLE">Admin Verified ({claim.verifiedBy})</span>
                          ) : (
                            <button className="btn btn-soft" style={{ padding: '4px 12px' }} onClick={() => handleVerifyDelivery(claim.id)}>
                              Admin Verify Delivery
                            </button>
                          )
                        )}
                      </div>
                    )}
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </section>

      {/* Section 5: Clean Centered Form & Lock Test (00:25 Get in Touch) */}
      <section id="tools-section" className="section-wrap">
        <h2 className="section-heading">Manage Stock &amp; Concurrency</h2>
        <p className="section-caption">Log a donation bundle, run the 5-volunteer lock test, or export the audit ledger.</p>

        <div className="form-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
            <div className="mode-switch">
              <button className={`mode-btn ${bottomMode === 'donate' ? 'active' : ''}`} onClick={() => setBottomMode('donate')}>
                Log Bundle
              </button>
              <button className={`mode-btn ${bottomMode === 'volunteers' ? 'active' : ''}`} onClick={() => setBottomMode('volunteers')}>
                Volunteers ({data?.volunteers?.length ?? 0})
              </button>
              <button className={`mode-btn ${bottomMode === 'admin' ? 'active' : ''}`} onClick={() => setBottomMode('admin')}>
                Admin
              </button>
              <button className={`mode-btn ${bottomMode === 'lock' ? 'active' : ''}`} onClick={() => setBottomMode('lock')}>
                5-Volunteer Lock Test
              </button>
              <button className={`mode-btn ${bottomMode === 'audit' ? 'active' : ''}`} onClick={() => setBottomMode('audit')}>
                Audit ({data?.ledger?.length ?? 0})
              </button>
            </div>
            <button className="btn btn-soft" onClick={handleResetDemo}>Reset Demo</button>
          </div>

          {bottomMode === 'donate' && (
            <form onSubmit={handleCreateBundle}>
              <div className="field-grid">
                <div className="field">
                  <label>Collection Hub</label>
                  <select
                    value={newBundle.collectionPointId}
                    onChange={(e) => setNewBundle({ ...newBundle, collectionPointId: e.target.value })}
                  >
                    {(data?.collectionPoints || []).map((cp) => (
                      <option key={cp.id} value={cp.id}>{cp.name}</option>
                    ))}
                  </select>
                </div>
                <div className="field">
                  <label>Bundle Title</label>
                  <input
                    required
                    placeholder="e.g. Heavy Wool Pack E"
                    value={newBundle.title}
                    onChange={(e) => setNewBundle({ ...newBundle, title: e.target.value })}
                  />
                </div>
                <div className="field">
                  <label>Blankets</label>
                  <input
                    type="number"
                    min="0"
                    value={newBundle.blanketCount}
                    onChange={(e) => setNewBundle({ ...newBundle, blanketCount: e.target.value })}
                  />
                </div>
                <div className="field">
                  <label>Jackets</label>
                  <input
                    type="number"
                    min="0"
                    value={newBundle.jacketCount}
                    onChange={(e) => setNewBundle({ ...newBundle, jacketCount: e.target.value })}
                  />
                </div>
              </div>
              <div style={{ textAlign: 'center', marginTop: 22 }}>
                <button type="submit" className="btn btn-blue">Add Bundle to Stock</button>
              </div>
            </form>
          )}

          {bottomMode === 'volunteers' && (
            <div>
              <form onSubmit={submitRegisterVolunteer} style={{ marginBottom: 20 }}>
                <div className="field-grid">
                  <div className="field">
                    <label>Volunteer Name</label>
                    <input
                      required
                      placeholder="e.g. Kabir Mehta"
                      value={newVolunteer.name}
                      onChange={(e) => setNewVolunteer({ ...newVolunteer, name: e.target.value })}
                    />
                  </div>
                  <div className="field">
                    <label>Zone</label>
                    <select
                      value={newVolunteer.zone}
                      onChange={(e) => setNewVolunteer({ ...newVolunteer, zone: e.target.value })}
                    >
                      <option value="North Zone">North Zone</option>
                      <option value="Central Zone">Central Zone</option>
                      <option value="East Zone">East Zone</option>
                    </select>
                  </div>
                  <div className="field full">
                    <label>Vehicle Type</label>
                    <input
                      required
                      value={newVolunteer.vehicleType}
                      onChange={(e) => setNewVolunteer({ ...newVolunteer, vehicleType: e.target.value })}
                    />
                  </div>
                </div>
                <div style={{ marginTop: 14 }}>
                  <button type="submit" className="btn btn-blue">Register Volunteer</button>
                </div>
              </form>

              <div className="field" style={{ marginBottom: 14 }}>
                <label>Inspect Volunteer Profile &amp; Delivery History</label>
                <select value={selectedVolunteerId} onChange={(e) => setSelectedVolunteerId(e.target.value)}>
                  {(data?.volunteers || []).map((v) => (
                    <option key={v.id} value={v.id}>{v.name} · {v.zone} ({v.availability})</option>
                  ))}
                </select>
              </div>

              {(() => {
                const vol = (data?.volunteers || []).find((v) => v.id === selectedVolunteerId);
                if (!vol) return null;
                const volClaims = (data?.claims || []).filter((c) => c.volunteerName.toLowerCase() === vol.name.toLowerCase());
                const deliveredCount = volClaims.filter((c) => c.status === 'DELIVERED').length;
                const movedBlankets = volClaims.filter((c) => c.status !== 'RELEASED').reduce((s, c) => s + c.blanketsCount, 0);
                return (
                  <div className="race-row">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
                      <div>
                        <strong>{vol.name}</strong> · {vol.zone} · {vol.vehicleType}
                        <div style={{ fontSize: '0.8rem', color: 'var(--muted)' }}>
                          Active/Total runs: {volClaims.length} · Completed: {deliveredCount} · Blankets handled: {movedBlankets}
                        </div>
                      </div>
                      <div style={{ display: 'flex', gap: 6 }}>
                        {['AVAILABLE', 'BUSY', 'OFFLINE'].map((st) => (
                          <button
                            key={st}
                            type="button"
                            className={`btn ${vol.availability === st ? 'btn-dark' : 'btn-outline'}`}
                            style={{ padding: '5px 11px', fontSize: '0.75rem' }}
                            onClick={() => handleToggleVolunteerAvailability(vol.id, st)}
                          >
                            {st}
                          </button>
                        ))}
                      </div>
                    </div>
                  </div>
                );
              })()}
            </div>
          )}

          {bottomMode === 'admin' && adminSummary && (
            <div>
              <div className="field-grid" style={{ marginBottom: 18 }}>
                <div className="race-row" style={{ marginTop: 0 }}>
                  <div style={{ fontSize: '0.78rem', color: 'var(--muted)' }}>Donations / Available</div>
                  <div style={{ fontSize: '1.2rem', fontWeight: 600 }}>
                    {adminSummary.totalDonations} total · {adminSummary.availableBundles} available
                  </div>
                </div>
                <div className="race-row" style={{ marginTop: 0 }}>
                  <div style={{ fontSize: '0.78rem', color: 'var(--muted)' }}>Deliveries (Active / Completed / Verified)</div>
                  <div style={{ fontSize: '1.2rem', fontWeight: 600 }}>
                    {adminSummary.activeDeliveries} / {adminSummary.completedDeliveries} / {adminSummary.verifiedDeliveries}
                  </div>
                </div>
                <div className="race-row" style={{ marginTop: 0 }}>
                  <div style={{ fontSize: '0.78rem', color: 'var(--muted)' }}>Shelter Shortage &amp; Urgent</div>
                  <div style={{ fontSize: '1.2rem', fontWeight: 600 }}>
                    {adminSummary.pendingShelterBlankets} blankets · {adminSummary.urgentSheltersCount} critical
                  </div>
                </div>
                <div className="race-row" style={{ marginTop: 0 }}>
                  <div style={{ fontSize: '0.78rem', color: 'var(--muted)' }}>Volunteers &amp; Conflicts Blocked</div>
                  <div style={{ fontSize: '1.2rem', fontWeight: 600 }}>
                    {adminSummary.availableVolunteers}/{adminSummary.registeredVolunteers} ready · {adminSummary.conflictsBlocked} blocked
                  </div>
                </div>
              </div>
              <div style={{ fontSize: '0.84rem', color: 'var(--muted)', marginBottom: 12 }}>
                Available blankets by zone:{' '}
                {Object.entries(adminSummary.availableBlanketsByZone || {}).map(([z, qty]) => `${z}: ${qty}`).join(' · ') || 'None'}
              </div>
              {(data?.claims || []).filter((c) => c.status === 'DELIVERED' && !c.verifiedByAdmin).map((c) => (
                <div className="reroute-banner" key={c.id} style={{ background: 'var(--blue-soft)', color: 'var(--ink)' }}>
                  <span>Pending Admin Verification: <strong>{c.volunteerName}</strong> ({c.blanketsCount}B)</span>
                  <button className="btn btn-blue" onClick={() => handleVerifyDelivery(c.id)}>Verify Delivery</button>
                </div>
              ))}
            </div>
          )}

          {bottomMode === 'lock' && (
            <div>
              <div className="race-row" style={{ marginTop: 0, marginBottom: 16 }}>
                <div style={{ fontWeight: 600, fontSize: '0.9rem', marginBottom: 4 }}>
                  How Atomic Concurrency Protection Works
                </div>
                <div style={{ fontSize: '0.83rem', color: 'var(--ink-soft)' }}>
                  This live backend test spawns 5 concurrent threads that read the same bundle version and fire{' '}
                  <code>POST /api/claims</code> simultaneously. The database executes an atomic conditional update{' '}
                  (<code>version = expectedVersion AND status = AVAILABLE</code>). Exactly 1 volunteer wins; the other 4 receive HTTP 409 Conflict.
                </div>
              </div>

              <div className="field-grid">
                <div className="field">
                  <label>Available Bundle</label>
                  <select value={simBundleId} onChange={(e) => setSimBundleId(e.target.value)}>
                    <option value="">-- Select bundle --</option>
                    {availableBundles.map((b) => (
                      <option key={b.id} value={b.id}>{b.title} ({b.id}, v{b.version})</option>
                    ))}
                  </select>
                </div>
                <div className="field">
                  <label>Target Shelter</label>
                  <select value={simShelterId} onChange={(e) => setSimShelterId(e.target.value)}>
                    {(data?.shelters || []).map((s) => (
                      <option key={s.id} value={s.id}>{s.name}</option>
                    ))}
                  </select>
                </div>
              </div>
              <div style={{ textAlign: 'center', marginTop: 20 }}>
                <button className="btn btn-blue" disabled={simRunning} onClick={handleRunRaceSim}>
                  {simRunning ? 'Running 5 Threads...' : 'Run 5-Volunteer Lock Test'}
                </button>
              </div>

              {simResult && (
                <div style={{ marginTop: 20 }}>
                  <div className="race-row" style={{ background: simResult.passed ? 'var(--green-soft)' : 'var(--rose-soft)' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
                      <strong>
                        Bundle {simResult.bundleId} · Attempts: {simResult.totalThreads} · Succeeded: {simResult.successCount} · Rejected: {simResult.conflictCount}
                      </strong>
                      <span className={`pill ${simResult.passed ? 'pill-AVAILABLE' : 'pill-CRITICAL'}`}>
                        {simResult.passed ? 'PASS' : 'FAIL'} · Final Status: {simResult.finalBundleStatus}
                      </span>
                    </div>
                    <div style={{ fontSize: '0.8rem', marginTop: 6, color: 'var(--ink-soft)' }}>
                      {simResult.concurrencyExplanation}
                    </div>
                  </div>
                  {simResult.attempts.map((a, i) => (
                    <div className="race-row" key={i}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.82rem' }}>
                        <span><strong>{a.volunteerName}</strong> — {a.detail}</span>
                        <span className={`pill ${a.httpStatus === 201 ? 'pill-AVAILABLE' : 'pill-CRITICAL'}`}>
                          HTTP {a.httpStatus}
                        </span>
                      </div>
                      <div className="race-track">
                        <div className={a.httpStatus === 201 ? 'race-fill-201' : 'race-fill-409'} />
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {bottomMode === 'audit' && (
            <div>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: '0.85rem', color: 'var(--muted)' }}>
                  Immutable stock &amp; optimistic lock history ({data?.awsInfo?.storageBackend})
                </span>
                <a className="btn btn-dark" href={`${API_BASE}/export/audit.csv`} download="blanket-run-audit.csv">
                  Export CSV
                </a>
              </div>
              <div style={{ overflowX: 'auto' }}>
                <table className="clean-table">
                  <thead>
                    <tr>
                      <th>Action</th>
                      <th>Actor</th>
                      <th>Bundle</th>
                      <th>Lock</th>
                      <th>Detail</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(data?.ledger || []).slice(0, 10).map((entry) => (
                      <tr key={entry.id}>
                        <td>
                          <span className={`pill ${entry.action === 'CONFLICT_BLOCKED' ? 'pill-CRITICAL' : 'pill-NEUTRAL'}`}>
                            {entry.action}
                          </span>
                        </td>
                        <td>{entry.actor}</td>
                        <td>{entry.bundleId}</td>
                        <td>v{entry.lockVersion}</td>
                        <td style={{ color: 'var(--muted)' }}>{entry.detail}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </div>
      </section>

      {/* MODAL: CLAIM / SPLIT BUNDLE */}
      {claimModalBundle && (
        <div className="modal-backdrop" onClick={() => setClaimModalBundle(null)}>
          <form className="modal-card" onClick={(e) => e.stopPropagation()} onSubmit={submitClaim}>
            <h3 style={{ margin: '0 0 4px', fontSize: '1.3rem', fontWeight: 500 }}>Claim {claimModalBundle.title}</h3>
            <div style={{ fontSize: '0.84rem', color: 'var(--muted)', marginBottom: 16 }}>
              {claimModalBundle.blanketCount} blankets · {claimModalBundle.jacketCount} jackets · Lock v{claimModalBundle.version}
            </div>

            <div className="field-grid">
              <div className="field full">
                <label>Volunteer Name</label>
                <input
                  required
                  value={claimForm.volunteerName}
                  onChange={(e) => setClaimForm({ ...claimForm, volunteerName: e.target.value })}
                />
              </div>
              <div className="field full">
                <label>Deliver To Shelter</label>
                <select
                  value={claimForm.shelterId}
                  onChange={(e) => setClaimForm({ ...claimForm, shelterId: e.target.value })}
                >
                  {(data?.shelters || []).map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.name} ({s.remainingBlanketsNeeded} needed · {s.urgency})
                    </option>
                  ))}
                </select>
              </div>
              <div className="field full" style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                <input
                  id="splitToggle"
                  type="checkbox"
                  checked={claimForm.isSplit}
                  onChange={(e) => setClaimForm({ ...claimForm, isSplit: e.target.checked })}
                />
                <label htmlFor="splitToggle" style={{ margin: 0, cursor: 'pointer' }}>
                  Split bundle (leave remaining items at hub)
                </label>
              </div>
              {claimForm.isSplit && (
                <>
                  <div className="field">
                    <label>Blankets</label>
                    <input
                      type="number"
                      min="0"
                      max={claimModalBundle.blanketCount}
                      value={claimForm.claimBlankets}
                      onChange={(e) => setClaimForm({ ...claimForm, claimBlankets: e.target.value })}
                    />
                  </div>
                  <div className="field">
                    <label>Jackets</label>
                    <input
                      type="number"
                      min="0"
                      max={claimModalBundle.jacketCount}
                      value={claimForm.claimJackets}
                      onChange={(e) => setClaimForm({ ...claimForm, claimJackets: e.target.value })}
                    />
                  </div>
                </>
              )}
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, marginTop: 22 }}>
              <button type="button" className="btn btn-soft" onClick={() => setClaimModalBundle(null)}>Cancel</button>
              <button type="submit" className="btn btn-blue">Confirm Pickup</button>
            </div>
          </form>
        </div>
      )}

      {/* MODAL: UPDATE SHELTER NEED */}
      {shelterModal && (
        <div className="modal-backdrop" onClick={() => setShelterModal(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <h3 style={{ margin: '0 0 4px', fontSize: '1.3rem', fontWeight: 500 }}>Update {shelterModal.name}</h3>
            <div style={{ fontSize: '0.84rem', color: 'var(--muted)', marginBottom: 14 }}>
              Changes alert active volunteers who are already en route.
            </div>

            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 14 }}>
              <button
                type="button"
                className="btn btn-amber"
                onClick={() =>
                  submitShelterUpdate({
                    blanketsNeeded: shelterModal.blanketsFulfilled + 2,
                    jacketsNeeded: shelterModal.jacketsFulfilled + 1,
                    urgency: 'NORMAL',
                    notes: 'Another van covered most of tonight’s demand.'
                  })
                }
              >
                Simulate Reduced Need
              </button>
              <button
                type="button"
                className="btn btn-rose"
                onClick={() =>
                  submitShelterUpdate({
                    blanketsNeeded: shelterModal.blanketsFulfilled + 45,
                    jacketsNeeded: shelterModal.jacketsFulfilled + 20,
                    urgency: 'CRITICAL',
                    notes: 'Cold-wave surge: urgent blankets needed!'
                  })
                }
              >
                Simulate Urgent Surge
              </button>
            </div>

            <div className="field-grid">
              <div className="field">
                <label>Blankets Needed</label>
                <input
                  type="number"
                  min="0"
                  value={shelterForm.blanketsNeeded}
                  onChange={(e) => setShelterForm({ ...shelterForm, blanketsNeeded: e.target.value })}
                />
              </div>
              <div className="field">
                <label>Jackets Needed</label>
                <input
                  type="number"
                  min="0"
                  value={shelterForm.jacketsNeeded}
                  onChange={(e) => setShelterForm({ ...shelterForm, jacketsNeeded: e.target.value })}
                />
              </div>
              <div className="field full">
                <label>Urgency</label>
                <select
                  value={shelterForm.urgency}
                  onChange={(e) => setShelterForm({ ...shelterForm, urgency: e.target.value })}
                >
                  <option value="CRITICAL">CRITICAL</option>
                  <option value="HIGH">HIGH</option>
                  <option value="NORMAL">NORMAL</option>
                </select>
              </div>
              <div className="field full">
                <label>Note</label>
                <input
                  value={shelterForm.notes}
                  onChange={(e) => setShelterForm({ ...shelterForm, notes: e.target.value })}
                />
              </div>
            </div>

            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, marginTop: 22 }}>
              <button type="button" className="btn btn-soft" onClick={() => setShelterModal(null)}>Cancel</button>
              <button type="button" className="btn btn-blue" onClick={() => submitShelterUpdate()}>Save Update</button>
            </div>
          </div>
        </div>
      )}

      {/* MODAL: EDIT BUNDLE */}
      {editBundleModal && (
        <div className="modal-backdrop" onClick={() => setEditBundleModal(null)}>
          <form className="modal-card" onClick={(e) => e.stopPropagation()} onSubmit={submitEditBundle}>
            <h3 style={{ margin: '0 0 12px', fontSize: '1.3rem', fontWeight: 500 }}>Edit Bundle</h3>
            <div className="field-grid">
              <div className="field full">
                <label>Title</label>
                <input
                  required
                  value={editBundleForm.title}
                  onChange={(e) => setEditBundleForm({ ...editBundleForm, title: e.target.value })}
                />
              </div>
              <div className="field">
                <label>Blankets</label>
                <input
                  type="number"
                  min="0"
                  value={editBundleForm.blanketCount}
                  onChange={(e) => setEditBundleForm({ ...editBundleForm, blanketCount: e.target.value })}
                />
              </div>
              <div className="field">
                <label>Jackets</label>
                <input
                  type="number"
                  min="0"
                  value={editBundleForm.jacketCount}
                  onChange={(e) => setEditBundleForm({ ...editBundleForm, jacketCount: e.target.value })}
                />
              </div>
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, marginTop: 22 }}>
              <button type="button" className="btn btn-soft" onClick={() => setEditBundleModal(null)}>Cancel</button>
              <button type="submit" className="btn btn-blue">Save Changes</button>
            </div>
          </form>
        </div>
      )}

      {/* MODAL: ADD SHELTER */}
      {addShelterModal && (
        <div className="modal-backdrop" onClick={() => setAddShelterModal(false)}>
          <form className="modal-card" onClick={(e) => e.stopPropagation()} onSubmit={submitNewShelter}>
            <h3 style={{ margin: '0 0 12px', fontSize: '1.3rem', fontWeight: 500 }}>Add Night Shelter</h3>
            <div className="field-grid">
              <div className="field full">
                <label>Shelter Name</label>
                <input
                  required
                  placeholder="e.g. Anand Vihar Transit Camp"
                  value={newShelterForm.name}
                  onChange={(e) => setNewShelterForm({ ...newShelterForm, name: e.target.value })}
                />
              </div>
              <div className="field">
                <label>Zone</label>
                <select
                  value={newShelterForm.zone}
                  onChange={(e) => setNewShelterForm({ ...newShelterForm, zone: e.target.value })}
                >
                  <option value="North Zone">North Zone</option>
                  <option value="Central Zone">Central Zone</option>
                  <option value="East Zone">East Zone</option>
                </select>
              </div>
              <div className="field">
                <label>Urgency</label>
                <select
                  value={newShelterForm.urgency}
                  onChange={(e) => setNewShelterForm({ ...newShelterForm, urgency: e.target.value })}
                >
                  <option value="CRITICAL">CRITICAL</option>
                  <option value="HIGH">HIGH</option>
                  <option value="NORMAL">NORMAL</option>
                </select>
              </div>
              <div className="field">
                <label>Blankets Needed</label>
                <input
                  type="number"
                  min="0"
                  value={newShelterForm.blanketsNeeded}
                  onChange={(e) => setNewShelterForm({ ...newShelterForm, blanketsNeeded: e.target.value })}
                />
              </div>
              <div className="field">
                <label>Jackets Needed</label>
                <input
                  type="number"
                  min="0"
                  value={newShelterForm.jacketsNeeded}
                  onChange={(e) => setNewShelterForm({ ...newShelterForm, jacketsNeeded: e.target.value })}
                />
              </div>
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: 10, marginTop: 22 }}>
              <button type="button" className="btn btn-soft" onClick={() => setAddShelterModal(false)}>Cancel</button>
              <button type="submit" className="btn btn-blue">Create Shelter</button>
            </div>
          </form>
        </div>
      )}

      {toast && (
        <div className={`toast ${toast.type}`}>
          <span>{toast.text}</span>
          <button className="btn btn-soft" style={{ padding: '5px 12px' }} onClick={() => setToast(null)}>Close</button>
        </div>
      )}
    </div>
  );
}
