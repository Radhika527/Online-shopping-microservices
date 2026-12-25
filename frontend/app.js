/* ShopSphere — Modern Storefront wired to Spring Cloud API Gateway (:8080) */
(() => {
  'use strict';

  const STORAGE_KEYS = { token: 'shopsphere_jwt', user: 'shopsphere_user', cart: 'shopsphere_cart' };
  const state = {
    token: localStorage.getItem(STORAGE_KEYS.token) || null,
    user: safeJsonParse(localStorage.getItem(STORAGE_KEYS.user), null),
    cart: safeJsonParse(localStorage.getItem(STORAGE_KEYS.cart), []),
    products: [],
    activeCategory: 'ALL',
    searchQuery: '',
    activeView: 'shop',
  };

  function safeJsonParse(raw, fallback) {
    try { return raw ? JSON.parse(raw) : fallback; } catch { return fallback; }
  }
  function escapeHtml(value) {
    return String(value ?? '').replaceAll('&', '&amp;').replaceAll('<', '&lt;')
      .replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&#39;');
  }
  function money(value) { return `$${Number(value ?? 0).toFixed(2)}`; }
  function formatDate(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    return Number.isNaN(d.getTime()) ? String(iso) : d.toLocaleString();
  }
  function uuid() {
    if (window.crypto && typeof window.crypto.randomUUID === 'function') return window.crypto.randomUUID();
    return `id-${Date.now()}-${Math.random().toString(16).slice(2)}`;
  }
  function toast(message, type = 'info') {
    const el = document.createElement('div');
    el.className = `toast ${type}`;
    el.textContent = message;
    document.getElementById('toastContainer').appendChild(el);
    setTimeout(() => el.remove(), 3800);
  }
  function persistAuth() {
    if (state.token && state.user) {
      localStorage.setItem(STORAGE_KEYS.token, state.token);
      localStorage.setItem(STORAGE_KEYS.user, JSON.stringify(state.user));
    } else {
      localStorage.removeItem(STORAGE_KEYS.token);
      localStorage.removeItem(STORAGE_KEYS.user);
    }
  }
  function persistCart() { localStorage.setItem(STORAGE_KEYS.cart, JSON.stringify(state.cart)); }

  async function apiFetch(path, options = {}) {
    const headers = { ...(options.headers || {}) };
    if (options.body && !headers['Content-Type']) headers['Content-Type'] = 'application/json';
    if (state.token) headers['Authorization'] = `Bearer ${state.token}`;
    const res = await fetch(path, { ...options, headers });
    const isJson = (res.headers.get('content-type') || '').includes('application/json');
    const payload = res.status === 204 ? null : (isJson ? await res.json() : await res.text());
    if (!res.ok) {
      if (res.status === 401 && state.token && path !== '/api/auth/login') {
        logout(false);
        openAuthModal('login');
        toast('Session expired. Please sign in again.', 'error');
      }
      const message = (payload && typeof payload === 'object' && (payload.message || payload.error))
        || `Request failed (HTTP ${res.status})`;
      const err = new Error(message);
      err.status = res.status;
      throw err;
    }
    return payload;
  }

  async function checkHealth() {
    const pill = document.getElementById('healthPill');
    const text = document.getElementById('healthText');
    try {
      const data = await fetch('/health').then(r => r.json());
      if (data && data.status === 'UP') { pill.className = 'health-pill up'; text.textContent = 'API Online'; }
      else { pill.className = 'health-pill down'; text.textContent = 'Degraded'; }
    } catch { pill.className = 'health-pill down'; text.textContent = 'API Offline'; }
  }

  function renderAuthArea() {
    const area = document.getElementById('authArea');
    const addProductBtn = document.getElementById('addProductBtn');
    if (state.user && state.token) {
      addProductBtn.hidden = false;
      area.innerHTML = `<div class="user-chip"><span>${escapeHtml(state.user.fullName || state.user.email)}</span><button class="btn btn-ghost btn-sm" id="logoutBtn" type="button">Logout</button></div>`;
      document.getElementById('logoutBtn').addEventListener('click', () => logout(true));
    } else {
      addProductBtn.hidden = true;
      area.innerHTML = `<button class="btn btn-primary" id="openAuthBtn" type="button">Sign in</button>`;
      document.getElementById('openAuthBtn').addEventListener('click', () => openAuthModal('login'));
    }
  }

  function logout(notify = true) {
    state.token = null; state.user = null;
    persistAuth(); renderAuthArea();
    if (state.activeView === 'orders') renderOrders();
    if (state.activeView === 'payments') renderPayments();
    if (notify) toast('Signed out', 'info');
  }

  function openAuthModal(tab = 'login') {
    document.getElementById('authModal').hidden = false;
    switchAuthTab(tab);
  }
  function closeAuthModal() {
    document.getElementById('authModal').hidden = true;
    document.getElementById('loginError').hidden = true;
    document.getElementById('registerError').hidden = true;
  }
  function switchAuthTab(tab) {
    document.querySelectorAll('[data-auth-tab]').forEach(btn => btn.classList.toggle('active', btn.dataset.authTab === tab));
    document.getElementById('loginForm').hidden = tab !== 'login';
    document.getElementById('registerForm').hidden = tab !== 'register';
    document.getElementById('authTitle').textContent = tab === 'login' ? 'Sign in to ShopSphere' : 'Create your account';
  }

  function switchView(view) {
    state.activeView = view;
    document.querySelectorAll('.nav-link').forEach(btn => btn.classList.toggle('active', btn.dataset.view === view));
    document.querySelectorAll('.view').forEach(sec => sec.classList.toggle('active', sec.id === `view-${view}`));
    if (view === 'shop') loadProducts();
    if (view === 'orders') renderOrders();
    if (view === 'payments') renderPayments();
  }

  async function loadProducts() {
    const grid = document.getElementById('productsGrid');
    try {
      state.products = await apiFetch('/api/products');
      renderCategories(); renderProducts();
    } catch (err) {
      grid.innerHTML = `<div class="empty-state" style="grid-column:1/-1"><h3>Could not load products</h3><p>${escapeHtml(err.message)}</p><button class="btn btn-primary" id="retryProductsBtn" type="button">Retry</button></div>`;
      document.getElementById('retryProductsBtn')?.addEventListener('click', loadProducts);
    }
  }

  function renderCategories() {
    const chips = document.getElementById('categoryChips');
    const categories = ['ALL', ...new Set(state.products.map(p => p.category).filter(Boolean).sort())];
    chips.innerHTML = categories.map(cat => `<button class="chip ${state.activeCategory === cat ? 'active' : ''}" data-cat="${escapeHtml(cat)}" type="button">${cat === 'ALL' ? 'All Categories' : escapeHtml(cat)}</button>`).join('');
    chips.querySelectorAll('.chip').forEach(btn => btn.addEventListener('click', () => {
      state.activeCategory = btn.dataset.cat; renderCategories(); renderProducts();
    }));
  }

  function renderProducts() {
    const grid = document.getElementById('productsGrid');
    const q = state.searchQuery.trim().toLowerCase();
    const filtered = state.products.filter(p =>
      (state.activeCategory === 'ALL' || p.category === state.activeCategory) &&
      (!q || p.name.toLowerCase().includes(q) || (p.description || '').toLowerCase().includes(q))
    );
    if (filtered.length === 0) {
      grid.innerHTML = `<div class="empty-state" style="grid-column:1/-1"><h3>No products found</h3><p>Try clearing your filters or sign in to add a product.</p></div>`;
      return;
    }
    grid.innerHTML = filtered.map(p => {
      const qty = Number(p.quantity ?? 0);
      const cls = qty === 0 ? 'stock-out' : (qty <= 5 ? 'stock-low' : 'stock-ok');
      return `<article class="product-card">
        <div>
          <div class="product-meta"><span class="cat-tag">${escapeHtml(p.category)}</span><span class="stock-tag ${cls}">${qty === 0 ? 'Out of stock' : `${qty} in stock`}</span></div>
          <h3>${escapeHtml(p.name)}</h3>
          <p class="product-desc">${escapeHtml(p.description || 'Quality item ready to ship.')}</p>
        </div>
        <div class="product-foot">
          <span class="price">${money(p.price)}</span>
          <button class="btn btn-primary btn-sm" data-add-id="${p.id}" type="button" ${qty === 0 ? 'disabled' : ''}>${qty === 0 ? 'Unavailable' : 'Add to Cart'}</button>
        </div>
      </article>`;
    }).join('');
    grid.querySelectorAll('[data-add-id]').forEach(btn => btn.addEventListener('click', () => addToCart(Number(btn.dataset.addId))));
  }

  function addToCart(productId) {
    const product = state.products.find(p => p.id === productId);
    if (!product) return;
    const existing = state.cart.find(i => i.productId === productId);
    if (existing) {
      if (existing.quantity >= product.quantity) { toast(`Only ${product.quantity} available in stock`, 'error'); return; }
      existing.quantity += 1;
    } else {
      state.cart.push({ productId: product.id, name: product.name, price: Number(product.price), quantity: 1 });
    }
    persistCart(); renderCart(); toast(`Added ${product.name} to cart`, 'success');
  }

  function updateCartQty(productId, delta) {
    const idx = state.cart.findIndex(i => i.productId === productId);
    if (idx === -1) return;
    const nextQty = state.cart[idx].quantity + delta;
    const product = state.products.find(p => p.id === productId);
    if (nextQty <= 0) state.cart.splice(idx, 1);
    else if (product && nextQty > product.quantity) { toast(`Only ${product.quantity} available in stock`, 'error'); return; }
    else state.cart[idx].quantity = nextQty;
    persistCart(); renderCart();
  }

  function renderCart() {
    document.getElementById('cartCount').textContent = String(state.cart.reduce((s, i) => s + i.quantity, 0));
    document.getElementById('cartTotal').textContent = money(state.cart.reduce((s, i) => s + i.price * i.quantity, 0));
    document.getElementById('checkoutBtn').disabled = state.cart.length === 0;
    const list = document.getElementById('cartItems');
    if (state.cart.length === 0) {
      list.innerHTML = `<div class="empty-state"><h3>Your cart is empty</h3><p>Add items from the shop to place an order.</p></div>`;
      return;
    }
    list.innerHTML = state.cart.map(i => `<div class="cart-item">
      <div class="cart-item-info"><strong>${escapeHtml(i.name)}</strong><span>${money(i.price)} each</span></div>
      <div class="qty-control">
        <button type="button" data-qty-id="${i.productId}" data-delta="-1" aria-label="Decrease">−</button>
        <span>${i.quantity}</span>
        <button type="button" data-qty-id="${i.productId}" data-delta="1" aria-label="Increase">+</button>
      </div>
    </div>`).join('');
    list.querySelectorAll('[data-qty-id]').forEach(btn =>
      btn.addEventListener('click', () => updateCartQty(Number(btn.dataset.qtyId), Number(btn.dataset.delta))));
  }

  function openCart() { document.getElementById('cartBackdrop').hidden = false; document.getElementById('cartDrawer').hidden = false; }
  function closeCart() { document.getElementById('cartBackdrop').hidden = true; document.getElementById('cartDrawer').hidden = true; }

  async function checkout() {
    if (!state.token || !state.user) { closeCart(); openAuthModal('login'); toast('Please sign in to place an order', 'info'); return; }
    const btn = document.getElementById('checkoutBtn');
    const paymentMethod = document.getElementById('paymentMethodSelect').value;
    const simulatePaymentFailure = document.getElementById('simulateFailureCheckbox').checked;
    btn.disabled = true; btn.textContent = 'Processing…';
    try {
      const order = await apiFetch('/api/orders', {
        method: 'POST',
        headers: { 'Idempotency-Key': `ui-${uuid()}` },
        body: JSON.stringify({
          userId: state.user.id,
          items: state.cart.map(i => ({ productId: i.productId, quantity: i.quantity })),
          paymentMethod,
          simulatePaymentFailure,
        }),
      });
      state.cart = []; persistCart(); renderCart();
      document.getElementById('simulateFailureCheckbox').checked = false;
      closeCart();
      if (order.orderStatus === 'CONFIRMED') toast(`Order #${order.id} CONFIRMED (${money(order.totalAmount)})`, 'success');
      else if (order.orderStatus === 'PAYMENT_FAILED') toast(`Order #${order.id} payment declined — stock auto-restored!`, 'error');
      else toast(`Order #${order.id} placed (${order.orderStatus})`, 'info');
      await loadProducts(); switchView('orders');
    } catch (err) {
      toast(err.message, 'error');
    } finally {
      btn.textContent = 'Place Order & Pay'; btn.disabled = state.cart.length === 0;
    }
  }

  async function renderOrders() {
    const list = document.getElementById('ordersList');
    if (!state.token || !state.user) {
      list.innerHTML = `<div class="empty-state"><h3>Sign in to view your orders</h3><p>Orders are protected by JWT authentication.</p><button class="btn btn-primary" id="ordersSignInBtn" type="button">Sign in</button></div>`;
      document.getElementById('ordersSignInBtn')?.addEventListener('click', () => openAuthModal('login'));
      return;
    }
    try {
      const orders = await apiFetch(`/api/orders?userId=${encodeURIComponent(state.user.id)}`);
      if (orders.length === 0) { list.innerHTML = `<div class="empty-state"><h3>No orders yet</h3><p>Place your first order from the Shop tab.</p></div>`; return; }
      list.innerHTML = orders.map(o => {
        const nextStatus = ({ CONFIRMED: 'PROCESSING', PROCESSING: 'SHIPPED', SHIPPED: 'DELIVERED' })[o.orderStatus];
        const canCancel = ['PENDING', 'CONFIRMED', 'PROCESSING', 'PAYMENT_FAILED'].includes(o.orderStatus);
        const rows = (o.orderItems || []).map(it => `<tr><td>${escapeHtml(it.productName)}</td><td class="num">${it.quantity}</td><td class="num">${money(it.price)}</td><td class="num"><strong>${money(it.subtotal)}</strong></td></tr>`).join('');
        return `<article class="record-card">
          <div class="record-top"><div class="record-title"><h3>Order #${o.id}</h3><span class="status-pill status-${escapeHtml(o.orderStatus)}">${escapeHtml(o.orderStatus)}</span></div><strong class="price">${money(o.totalAmount)}</strong></div>
          <table class="items-table"><thead><tr><th>Product</th><th class="num">Qty</th><th class="num">Unit</th><th class="num">Subtotal</th></tr></thead><tbody>${rows}</tbody></table>
          <div class="record-foot"><span>Placed: ${escapeHtml(formatDate(o.orderDate))}</span><div class="action-row">
            ${nextStatus ? `<button class="btn btn-ghost btn-sm" data-order-id="${o.id}" data-status="${nextStatus}" type="button">Mark ${nextStatus}</button>` : ''}
            ${canCancel ? `<button class="btn btn-danger btn-sm" data-order-id="${o.id}" data-status="CANCELLED" type="button">Cancel</button>` : ''}
          </div></div>
        </article>`;
      }).join('');
      list.querySelectorAll('[data-order-id]').forEach(btn =>
        btn.addEventListener('click', () => updateOrderStatus(Number(btn.dataset.orderId), btn.dataset.status)));
    } catch (err) {
      list.innerHTML = `<div class="empty-state"><h3>Could not load orders</h3><p>${escapeHtml(err.message)}</p></div>`;
    }
  }

  async function updateOrderStatus(orderId, status) {
    try {
      await apiFetch(`/api/orders/${orderId}/status`, { method: 'PUT', body: JSON.stringify({ status }) });
      toast(`Order #${orderId} updated to ${status}`, 'success');
      renderOrders(); if (status === 'CANCELLED') loadProducts();
    } catch (err) { toast(err.message, 'error'); }
  }

  async function renderPayments() {
    const list = document.getElementById('paymentsList');
    if (!state.token || !state.user) {
      list.innerHTML = `<div class="empty-state"><h3>Sign in to view payment history</h3><p>Payment records are protected by JWT authentication.</p><button class="btn btn-primary" id="paymentsSignInBtn" type="button">Sign in</button></div>`;
      document.getElementById('paymentsSignInBtn')?.addEventListener('click', () => openAuthModal('login'));
      return;
    }
    try {
      const payments = await apiFetch(`/api/payments?userId=${encodeURIComponent(state.user.id)}`);
      if (payments.length === 0) { list.innerHTML = `<div class="empty-state"><h3>No payments yet</h3><p>Complete a checkout to see transaction records here.</p></div>`; return; }
      list.innerHTML = payments.map(p => `<article class="record-card">
        <div class="record-top"><div class="record-title"><h3>Payment #${p.id} · Order #${p.orderId}</h3><span class="status-pill status-${escapeHtml(p.paymentStatus)}">${escapeHtml(p.paymentStatus)}</span></div><strong class="price">${money(p.amount)}</strong></div>
        <div class="record-foot"><span>Ref: <code>${escapeHtml(p.transactionReference)}</code> · Method: <strong>${escapeHtml(p.paymentMethod)}</strong> · ${escapeHtml(formatDate(p.paymentDate))}</span>
          <div class="action-row">${p.failureReason ? `<span style="color:var(--danger)">${escapeHtml(p.failureReason)}</span>` : ''}${p.paymentStatus === 'SUCCESS' ? `<button class="btn btn-danger btn-sm" data-refund-id="${p.id}" type="button">Refund</button>` : ''}</div>
        </div>
      </article>`).join('');
      list.querySelectorAll('[data-refund-id]').forEach(btn =>
        btn.addEventListener('click', () => refundPayment(Number(btn.dataset.refundId))));
    } catch (err) {
      list.innerHTML = `<div class="empty-state"><h3>Could not load payments</h3><p>${escapeHtml(err.message)}</p></div>`;
    }
  }

  async function refundPayment(paymentId) {
    try {
      await apiFetch(`/api/payments/${paymentId}/refund`, { method: 'POST' });
      toast(`Payment #${paymentId} refunded`, 'success'); renderPayments();
    } catch (err) { toast(err.message, 'error'); }
  }

  function bindEvents() {
    document.getElementById('brandBtn').addEventListener('click', () => switchView('shop'));
    document.querySelectorAll('.nav-link').forEach(btn => btn.addEventListener('click', () => switchView(btn.dataset.view)));
    document.getElementById('searchInput').addEventListener('input', e => { state.searchQuery = e.target.value; renderProducts(); });
    document.getElementById('cartBtn').addEventListener('click', openCart);
    document.getElementById('closeCartBtn').addEventListener('click', closeCart);
    document.getElementById('cartBackdrop').addEventListener('click', closeCart);
    document.getElementById('checkoutBtn').addEventListener('click', checkout);
    document.getElementById('refreshOrdersBtn').addEventListener('click', renderOrders);
    document.getElementById('refreshPaymentsBtn').addEventListener('click', renderPayments);
    document.getElementById('closeAuthBtn').addEventListener('click', closeAuthModal);
    document.getElementById('authModal').addEventListener('click', e => { if (e.target.id === 'authModal') closeAuthModal(); });
    document.querySelectorAll('[data-auth-tab]').forEach(btn => btn.addEventListener('click', () => switchAuthTab(btn.dataset.authTab)));

    document.getElementById('loginForm').addEventListener('submit', async e => {
      e.preventDefault();
      const errBox = document.getElementById('loginError'); errBox.hidden = true;
      const fd = new FormData(e.target);
      try {
        const res = await apiFetch('/api/auth/login', { method: 'POST', body: JSON.stringify({ email: fd.get('email'), password: fd.get('password') }) });
        state.token = res.accessToken; state.user = res.user; persistAuth(); renderAuthArea(); closeAuthModal(); e.target.reset();
        toast(`Welcome back, ${res.user.fullName}!`, 'success');
        if (state.activeView === 'orders') renderOrders();
        if (state.activeView === 'payments') renderPayments();
      } catch (err) { errBox.textContent = err.message; errBox.hidden = false; }
    });

    document.getElementById('registerForm').addEventListener('submit', async e => {
      e.preventDefault();
      const errBox = document.getElementById('registerError'); errBox.hidden = true;
      const fd = new FormData(e.target);
      const email = fd.get('email'); const password = fd.get('password');
      try {
        await apiFetch('/api/users', { method: 'POST', body: JSON.stringify({ fullName: fd.get('fullName'), email, password, phoneNumber: fd.get('phoneNumber'), address: fd.get('address') }) });
        const loginRes = await apiFetch('/api/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) });
        state.token = loginRes.accessToken; state.user = loginRes.user; persistAuth(); renderAuthArea(); closeAuthModal(); e.target.reset();
        toast(`Account created! Signed in as ${loginRes.user.fullName}`, 'success');
      } catch (err) { errBox.textContent = err.message; errBox.hidden = false; }
    });

    document.getElementById('addProductBtn').addEventListener('click', () => {
      document.getElementById('productError').hidden = true;
      document.getElementById('productModal').hidden = false;
    });
    document.getElementById('closeProductBtn').addEventListener('click', () => { document.getElementById('productModal').hidden = true; });
    document.getElementById('productModal').addEventListener('click', e => { if (e.target.id === 'productModal') document.getElementById('productModal').hidden = true; });
    document.getElementById('productForm').addEventListener('submit', async e => {
      e.preventDefault();
      const errBox = document.getElementById('productError'); errBox.hidden = true;
      const fd = new FormData(e.target);
      try {
        await apiFetch('/api/products', { method: 'POST', body: JSON.stringify({ name: fd.get('name'), category: fd.get('category'), price: Number(fd.get('price')), quantity: Number(fd.get('quantity')), description: fd.get('description') || null }) });
        e.target.reset(); document.getElementById('productModal').hidden = true;
        toast('Product created!', 'success'); await loadProducts();
      } catch (err) { errBox.textContent = err.message; errBox.hidden = false; }
    });
  }

  bindEvents(); renderAuthArea(); renderCart(); checkHealth(); setInterval(checkHealth, 30000); loadProducts();
})();
