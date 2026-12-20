(() => {
    'use strict';

    const $ = (selector, root = document) => root.querySelector(selector);
    const view = $('#view');
    const state = {
        token: localStorage.getItem('shop_token') || '',
        user: null,
        cartCount: 0
    };

    const esc = (value) => String(value ?? '').replace(/[&<>"']/g, (c) => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));
    const money = (value) => '¥' + Number(value || 0).toFixed(2);

    /** 商品名只保留主体名称，去掉颜色 / 尺码 / 数量 / 规格等后缀 */
    const SPEC_WORDS = new Set([
        '基础款', '简约款', '普通装', '散装称重', '净重', '可水洗', '床适用', '单只装', '整箱',
        '独立小包', '入耳式', '头戴式', '米白色', '卡其色', '大地色系', '滋润款', '加厚款',
        '清香型', '生鲜直发', '款', '版', '色', '装', '码', '系', '型', '适用', '称重',
        '基础', '简约', '普通', '滋润', '经典', '旗舰', '标准', '升级', '高配', '低配',
        '深空灰', '黑色', '白色', '红色', '蓝色', '灰色', '银色', '金色', '粉色', '绿色',
        '紫色', '橙色', '棕色', '藏青色', '米色', '咖啡色', '透明', '均码', '大号', '中号', '小号'
    ]);
    function cleanProductName(name) {
        const parts = String(name || '').trim().split(/\s+/).filter(Boolean);
        while (parts.length > 1) {
            const t = parts[parts.length - 1];
            const isSpec = SPEC_WORDS.has(t.toLowerCase())
                || /^[smxl]{1,4}$/i.test(t)
                || /^\d+(?:\.\d+)?(?:ml|g|kg|cm|mm|m|mah|gb|tb|寸|英寸|码|片|件|装|只|条|卷|斤|张|本|瓶|罐|套|块|台|部|袋|次|对|副|把|支|包|双|个|%)?$/i.test(t)
                || /^\d+×\d+(?:\.\d+)?(?:cm|mm|m)?$/i.test(t)
                || /(款|版|色|装|码|系|型|适用|称重|净重|宽|高|长)$/.test(t);
            if (!isSpec) break;
            parts.pop();
        }
        return parts.join(' ');
    }

    /** 解析商品规格选项，回退为单规格 */
    function parseSpecOptions(product) {
        try {
            if (product.specOptions) {
                const arr = JSON.parse(product.specOptions);
                if (Array.isArray(arr) && arr.length) return arr;
            }
        } catch (error) { /* 解析失败回退单规格 */ }
        return [{ label: product.spec || '默认', price: product.price }];
    }

    /** 读取当前 hash 中的查询参数，如 #/products?category=服装 */
    function hashQuery() {
        const hash = location.hash || '';
        const qIndex = hash.indexOf('?');
        const params = {};
        if (qIndex >= 0) {
            new URLSearchParams(hash.slice(qIndex + 1)).forEach((v, k) => { params[k] = v; });
        }
        return params;
    }

    let toastTimer = null;
    function toast(message, type = '') {
        const el = $('#toast');
        el.textContent = message;
        el.className = 'toast ' + type;
        el.hidden = false;
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => { el.hidden = true; }, 2800);
    }

    async function api(path, options = {}) {
        const headers = Object.assign({}, options.headers || {});
        if (state.token) headers['Authorization'] = 'Bearer ' + state.token;
        if (options.body && typeof options.body !== 'string' && !(options.body instanceof FormData)) {
            headers['Content-Type'] = 'application/json';
            options.body = JSON.stringify(options.body);
        }
        let response, json;
        try {
            response = await fetch(path, Object.assign({}, options, { headers }));
            json = await response.json();
        } catch (error) {
            throw new Error('网络请求失败：' + error.message);
        }
        if (response.status === 401 && state.token) {
            state.token = '';
            state.user = null;
            localStorage.removeItem('shop_token');
            updateUserArea();
            openAuth('login');
            throw new Error('登录已过期，请重新登录');
        }
        if (!response.ok || json.code !== 200) {
            throw new Error(json.message || '网络请求失败，请稍后再试');
        }
        return json.data;
    }

    /* ---------------- 用户与购物车状态 ---------------- */

    function updateUserArea() {
        const chip = $('#userChip');
        const loginBtn = $('#loginBtn');
        const registerBtn = $('#registerBtn');
        const logoutBtn = $('#logoutBtn');
        const adminNav = $('#adminNav');
        const centerNav = $('#centerNav');
        if (state.user) {
            chip.textContent = (state.user.nickname || state.user.username)
                + (state.user.role === 'ADMIN' ? ' · 管理员' : '');
            chip.hidden = false;
            loginBtn.hidden = true;
            registerBtn.hidden = true;
            logoutBtn.hidden = false;
            centerNav.hidden = false;
            adminNav.hidden = state.user.role !== 'ADMIN';
        } else {
            chip.hidden = true;
            loginBtn.hidden = false;
            registerBtn.hidden = false;
            logoutBtn.hidden = true;
            centerNav.hidden = true;
            adminNav.hidden = true;
        }
    }

    async function loadUser() {
        if (!state.token) return;
        try {
            state.user = await api('/api/auth/me');
        } catch (error) {
            /* api 内部已处理 401 */
        }
        updateUserArea();
    }

    async function refreshCartCount() {
        const badge = $('#cartCount');
        if (!state.token) {
            state.cartCount = 0;
            badge.textContent = '0';
            return;
        }
        try {
            const items = await api('/api/cart');
            state.cartCount = items.reduce((sum, item) => sum + (item.quantity || 0), 0);
            badge.textContent = String(state.cartCount);
        } catch (error) {
            badge.textContent = '0';
        }
    }

    /* ---------------- 登录 / 注册 ---------------- */

    function openAuth(tab = 'login') {
        const modal = $('#authModal');
        modal.hidden = false;
        switchAuthTab(tab);
    }

    function closeAuth() {
        $('#authModal').hidden = true;
    }

    function switchAuthTab(tab) {
        document.querySelectorAll('.tab').forEach((btn) => {
            btn.classList.toggle('active', btn.dataset.tab === tab);
        });
        $('#loginForm').hidden = tab !== 'login';
        $('#registerForm').hidden = tab !== 'register';
        $('#modalTitle').textContent = tab === 'login' ? '欢迎回来' : '创建账号';
        $('#modalSub').textContent = tab === 'login'
            ? '登录后即可使用购物车、下单与订单管理'
            : '注册后自动登录，开始购物';
    }

    async function doLogin(username, password) {
        const data = await api('/api/auth/login', { method: 'POST', body: { username, password } });
        state.token = data.token;
        localStorage.setItem('shop_token', data.token);
        await loadUser();
        await refreshCartCount();
        closeAuth();
        toast('登录成功，欢迎 ' + data.nickname, 'ok');
        render();
    }

    function openProfile() {
        if (!state.token) { openAuth('login'); return; }
        $('#profileNickname').value = state.user?.nickname || '';
        const preview = $('#avatarPreview');
        if (state.user?.avatar) {
            preview.src = state.user.avatar;
            preview.hidden = false;
        } else {
            preview.hidden = true;
        }
        $('#profileModal').hidden = false;
    }

    function closeProfile() {
        $('#profileModal').hidden = true;
    }

    function openPassword() {
        if (!state.token) { openAuth('login'); return; }
        $('#passwordForm').reset();
        $('#passwordModal').hidden = false;
    }

    function closePassword() {
        $('#passwordModal').hidden = true;
    }

    function openAddress() {
        if (!state.token) { openAuth('login'); return; }
        resetAddressForm();
        $('#addressModal').hidden = false;
        loadAddressList();
    }

    function closeAddress() {
        $('#addressModal').hidden = true;
    }

    function resetAddressForm() {
        $('#addrId').value = '';
        $('#addressForm').reset();
        $('#addressFormWrap').hidden = true;
        $('#addrAddWrap').hidden = false;
    }

    async function loadAddressList() {
        const box = $('#addressList');
        if (!box) return;
        let list = [];
        try { list = await api('/api/address') || []; } catch (error) { box.innerHTML = '<div class="empty">地址加载失败</div>'; return; }
        if (!list.length) { box.innerHTML = '<div class="empty">还没有收货地址，点击下方按钮添加</div>'; return; }
        box.innerHTML = list.map((a) => `
            <div class="addr-item ${a.isDefault ? 'default' : ''}">
                <div class="addr-main">
                    <div class="addr-line"><strong>${esc(a.receiver)}</strong><span>${esc(a.phone)}</span></div>
                    <div class="addr-detail">${esc(a.region || '')} ${esc(a.detail || '')}</div>
                </div>
                <div class="addr-ops">
                    ${a.isDefault ? '<span class="addr-default-tag">默认</span>' : `<button class="btn btn-outline btn-sm" data-set-default="${a.id}">设为默认</button>`}
                    <button class="btn btn-outline btn-sm" data-edit-addr="${a.id}">修改</button>
                    <button class="btn btn-danger-outline btn-sm" data-del-addr="${a.id}">删除</button>
                </div>
            </div>`).join('');

        box.querySelectorAll('[data-set-default]').forEach((btn) => {
            btn.addEventListener('click', async () => {
                try {
                    await api('/api/address/' + btn.dataset.setDefault + '/default', { method: 'PUT' });
                    toast('已设为默认地址', 'ok');
                    loadAddressList();
                    if (currentRoute().name === 'center') render();
                } catch (error) { toast(error.message, 'err'); }
            });
        });
        box.querySelectorAll('[data-edit-addr]').forEach((btn) => {
            btn.addEventListener('click', () => {
                const addr = list.find((x) => String(x.id) === btn.dataset.editAddr);
                if (!addr) return;
                $('#addrId').value = addr.id;
                $('#addrReceiver').value = addr.receiver || '';
                $('#addrPhone').value = addr.phone || '';
                $('#addrRegion').value = addr.region || '';
                $('#addrDetail').value = addr.detail || '';
                $('#addressFormWrap').hidden = false;
                $('#addrAddWrap').hidden = true;
            });
        });
        box.querySelectorAll('[data-del-addr]').forEach((btn) => {
            btn.addEventListener('click', async () => {
                if (!window.confirm('确定删除该收货地址吗？')) return;
                try {
                    await api('/api/address/' + btn.dataset.delAddr, { method: 'DELETE' });
                    toast('地址已删除', 'ok');
                    loadAddressList();
                    if (currentRoute().name === 'center') render();
                } catch (error) { toast(error.message, 'err'); }
            });
        });
    }

    function showAddressForm() {
        resetAddressForm();
        $('#addressFormWrap').hidden = false;
        $('#addrAddWrap').hidden = true;
    }

    function bindAuth() {
        $('#loginBtn').addEventListener('click', () => openAuth('login'));
        $('#registerBtn').addEventListener('click', () => openAuth('register'));
        $('#logoutBtn').addEventListener('click', () => {
            state.token = '';
            state.user = null;
            localStorage.removeItem('shop_token');
            updateUserArea();
            refreshCartCount();
            toast('已退出登录');
            location.hash = '#/home';
            render();
        });
        $('#authClose').addEventListener('click', closeAuth);
        $('#authModal').addEventListener('click', (event) => {
            if (event.target.id === 'authModal') closeAuth();
        });
        document.querySelectorAll('.tab').forEach((btn) => {
            btn.addEventListener('click', () => switchAuthTab(btn.dataset.tab));
        });
        $('#loginForm').addEventListener('submit', async (event) => {
            event.preventDefault();
            const form = new FormData(event.target);
            try {
                await doLogin(form.get('username').trim(), form.get('password'));
            } catch (error) {
                toast(error.message, 'err');
            }
        });
        $('#registerForm').addEventListener('submit', async (event) => {
            event.preventDefault();
            const form = new FormData(event.target);
            const username = form.get('username').trim();
            const password = form.get('password');
            const nickname = form.get('nickname').trim();
            try {
                await api('/api/auth/register', {
                    method: 'POST',
                    body: { username, password, nickname: nickname || username }
                });
                await doLogin(username, password);
                toast('注册成功，已自动登录', 'ok');
            } catch (error) {
                toast(error.message, 'err');
            }
        });

        // 个人资料弹窗
        $('#profileClose').addEventListener('click', closeProfile);
        $('#profileModal').addEventListener('click', (event) => {
            if (event.target.id === 'profileModal') closeProfile();
        });
        $('#profileForm').addEventListener('submit', async (event) => {
            event.preventDefault();
            try {
                state.user = await api('/api/user/profile', {
                    method: 'PUT',
                    body: { nickname: $('#profileNickname').value.trim() }
                });
                updateUserArea();
                closeProfile();
                toast('资料已保存', 'ok');
                if (currentRoute().name === 'center') render();
            } catch (error) {
                toast(error.message, 'err');
            }
        });
        $('#avatarFile').addEventListener('change', async (event) => {
            const file = event.target.files && event.target.files[0];
            if (!file) return;
            const formData = new FormData();
            formData.append('file', file);
            try {
                state.user = await api('/api/user/avatar', { method: 'POST', body: formData });
                updateUserArea();
                const preview = $('#avatarPreview');
                preview.src = state.user.avatar;
                preview.hidden = false;
                toast('头像已更新', 'ok');
                if (currentRoute().name === 'center') render();
            } catch (error) {
                toast(error.message, 'err');
            }
        });

        // 修改密码弹窗
        $('#passwordClose').addEventListener('click', closePassword);
        $('#passwordModal').addEventListener('click', (event) => {
            if (event.target.id === 'passwordModal') closePassword();
        });
        $('#passwordForm').addEventListener('submit', async (event) => {
            event.preventDefault();
            const oldPwd = $('#oldPassword').value;
            const newPwd = $('#newPassword').value;
            const confirm = $('#confirmPassword').value;
            if (newPwd.length < 6) { toast('新密码至少 6 位', 'err'); return; }
            if (newPwd !== confirm) { toast('两次输入的新密码不一致', 'err'); return; }
            try {
                await api('/api/user/password', {
                    method: 'PUT',
                    body: { oldPassword: oldPwd, newPassword: newPwd }
                });
                closePassword();
                toast('密码已修改', 'ok');
            } catch (error) { toast(error.message, 'err'); }
        });

        // 收货地址弹窗
        $('#addressClose').addEventListener('click', closeAddress);
        $('#addressModal').addEventListener('click', (event) => {
            if (event.target.id === 'addressModal') closeAddress();
        });
        $('#addrAddBtn').addEventListener('click', showAddressForm);
        $('#addrCancel').addEventListener('click', resetAddressForm);
        $('#addressForm').addEventListener('submit', async (event) => {
            event.preventDefault();
            const id = $('#addrId').value;
            const body = {
                receiver: $('#addrReceiver').value.trim(),
                phone: $('#addrPhone').value.trim(),
                region: $('#addrRegion').value.trim(),
                detail: $('#addrDetail').value.trim()
            };
            try {
                if (id) {
                    await api('/api/address/' + id, { method: 'PUT', body });
                } else {
                    await api('/api/address', { method: 'POST', body });
                }
                toast('地址已保存', 'ok');
                resetAddressForm();
                loadAddressList();
                if (currentRoute().name === 'center') render();
            } catch (error) { toast(error.message, 'err'); }
        });
    }

    /* ---------------- 公共组件 ---------------- */

    async function loadCategories() {
        try { return await api('/api/product/categories') || []; } catch (error) { return []; }
    }

    function categoryNavHtml(categories, activeCat = '') {
        const allLink = '#/products';
        const catLinks = (categories || []).map((cat) => {
            const href = '#/products?category=' + encodeURIComponent(cat);
            const active = cat === activeCat ? ' active' : '';
            return `<a class="${active}" href="${href}">${esc(cat)}</a>`;
        }).join('');
        const dropItems = ['<a href="' + allLink + '">全部商品</a>']
            .concat((categories || []).map((cat) =>
                `<a href="#/products?category=${encodeURIComponent(cat)}">${esc(cat)}</a>`)).join('');
        return `
            <div class="cat-bar">
                <div class="cat-dropdown">
                    <button class="cat-drop-btn" type="button">全部分类 <span class="caret">▾</span></button>
                    <div class="cat-drop-panel">${dropItems}</div>
                </div>
                <nav class="cat-links">
                    <a href="#/home">首页</a>
                    ${catLinks}
                </nav>
            </div>`;
    }

    function soldText(product) {
        const sold = Number(product.soldCount || 0);
        return sold > 0 ? '已售 ' + sold + '+' : '热销中';
    }

    function productCard(product) {
        const stock = product.stock ?? 0;
        const soldOut = stock === 0;
        return `
            <article class="product-card">
                <a class="product-img" href="#/product/${product.id}">
                    <img src="${esc(product.imgUrl || '/images/default-product.svg')}" alt="${esc(cleanProductName(product.name))}" loading="lazy">
                </a>
                <div class="product-body">
                    <span class="tag">${esc(product.category || '精选')}</span>
                    <h3 class="product-name"><a href="#/product/${product.id}">${esc(cleanProductName(product.name))}</a></h3>
                    <div class="product-meta">
                        <span class="price"><small>¥</small>${Number(product.price || 0).toFixed(2)}</span>
                        <span class="stock ${soldOut ? 'zero' : ''}">${soldOut ? '已售罄' : soldText(product)}</span>
                    </div>
                </div>
            </article>`;
    }

    function formatTime(value) {
        if (!value) return '—';
        return String(value).replace('T', ' ').slice(0, 19);
    }

    function pagerHtml(page, totalPages) {
        const buttons = [];
        const start = Math.max(0, page - 3);
        const end = Math.min(totalPages - 1, page + 3);
        for (let i = start; i <= end; i++) {
            buttons.push(`<button class="btn btn-sm ${i === page ? 'btn-primary' : 'btn-outline'}" data-page="${i}">${i + 1}</button>`);
        }
        return `
            <button class="btn btn-outline btn-sm" data-page="${Math.max(0, page - 1)}" ${page === 0 ? 'disabled' : ''}>上一页</button>
            ${buttons.join('')}
            <button class="btn btn-outline btn-sm" data-page="${Math.min(totalPages - 1, page + 1)}" ${page >= totalPages - 1 ? 'disabled' : ''}>下一页</button>
            <span class="page-info">共 ${totalPages} 页</span>`;
    }

    async function addToCart(productId, quantity = 1, goCart = false, specLabel = '') {
        try {
            await api('/api/cart/items', {
                method: 'POST',
                body: { productId: Number(productId), quantity, specLabel: specLabel || '' }
            });
            await refreshCartCount();
            toast('已加入购物车', 'ok');
            if (goCart) location.hash = '#/cart';
        } catch (error) {
            toast(error.message, 'err');
        }
    }

    async function buyNow(productId) {
        if (!state.token) { openAuth('login'); return; }
        try {
            const order = await api('/api/orders/buy-now', {
                method: 'POST',
                body: { productId: Number(productId), specLabel: '', quantity: 1 }
            });
            toast('下单成功：' + order.orderNo, 'ok');
            await refreshCartCount();
            location.hash = '#/orders';
            render();
        } catch (error) {
            toast(error.message, 'err');
        }
    }

    /* ---------------- 页面：首页 ---------------- */

    async function renderHome() {
        const categories = await loadCategories();
        view.innerHTML = `
            ${categoryNavHtml(categories)}
            <section class="banner">
                <div class="banner-text">
                    <span class="banner-eyebrow">品质生活甄选商城</span>
                    <h1>品质好物<br>一站购齐</h1>
                    <p>精选数码、服饰、鞋包、日用、生鲜与零食，好价现货，安心选购。</p>
                    <form class="home-search" id="homeSearch">
                        <input id="homeKeyword" type="text" placeholder="搜索商品关键字" autocomplete="off">
                        <button class="btn btn-light" type="submit">搜索</button>
                    </form>
                    <div class="banner-tags">
                        <span>正品保障</span><span>现货速发</span><span>售后无忧</span>
                    </div>
                </div>
                <div class="banner-art"><img src="/images/mall-banner.png" alt="品质生活好物"></div>
            </section>
            <a class="promo-strip" href="#/seckill">
                <span class="announce-tag">限时活动</span>
                <span>每日精选好物限量抢购，先到先得</span>
                <span class="promo-strip-cta">前往秒杀专场 →</span>
            </a>
            <section class="section">
                <h2 class="section-title">热卖推荐</h2>
                <div class="grid" id="featured"><div class="empty">正在加载商品…</div></div>
            </section>`;
        try {
            const data = await api('/api/product/hot?size=8');
            const hot = data && data.length ? data : [];
            $('#featured').innerHTML = hot.map(productCard).join('') || '<div class="empty">暂无推荐商品</div>';
        } catch (error) {
            $('#featured').innerHTML = '<div class="empty">商品加载失败：' + esc(error.message) + '</div>';
        }
        $('#homeSearch').addEventListener('submit', (event) => {
            event.preventDefault();
            const kw = $('#homeKeyword').value.trim();
            location.hash = '#/products' + (kw ? '?keyword=' + encodeURIComponent(kw) : '');
        });
    }

    /* ---------------- 页面：商品列表 ---------------- */

    async function renderProducts() {
        const q = hashQuery();
        const currentCategory = q.category || '';
        const categories = await loadCategories();
        view.innerHTML = `
            ${categoryNavHtml(categories, currentCategory)}
            <div class="page-head">
                <div><h1>${currentCategory || '全部商品'}</h1></div>
            </div>
            <div class="filter-bar">
                <label>关键字<input id="fKeyword" placeholder="搜索商品名称"></label>
                <label>最低价<input id="fMin" type="number" step="0.01" min="0" placeholder="0"></label>
                <label>最高价<input id="fMax" type="number" step="0.01" min="0" placeholder="不限"></label>
                <button class="btn btn-primary" id="fSearch">搜索</button>
                <button class="btn btn-outline" id="fReset">重置</button>
            </div>
            <div class="grid" id="productGrid"><div class="empty">正在加载商品…</div></div>
            <div class="pagination" id="pager"></div>`;

        $('#fKeyword').value = q.keyword || '';
        $('#fMin').value = q.minPrice || '';
        $('#fMax').value = q.maxPrice || '';

        async function load(page) {
            const params = new URLSearchParams({ page: String(page), size: '15' });
            const keyword = $('#fKeyword').value.trim();
            const min = $('#fMin').value.trim();
            const max = $('#fMax').value.trim();
            if (currentCategory) params.set('category', currentCategory);
            if (keyword) params.set('keyword', keyword);
            if (min) params.set('minPrice', min);
            if (max) params.set('maxPrice', max);
            try {
                const data = await api('/api/product?' + params.toString());
                $('#productGrid').innerHTML = data.content.length
                    ? data.content.map(productCard).join('')
                    : '<div class="empty">暂无匹配商品</div>';
                $('#pager').innerHTML = pagerHtml(data.page, Math.max(data.totalPages, 1));
                $('#pager').querySelectorAll('[data-page]').forEach((btn) => {
                    btn.addEventListener('click', () => load(Number(btn.dataset.page)));
                });
            } catch (error) {
                toast(error.message, 'err');
            }
        }

        $('#fSearch').addEventListener('click', () => load(0));
        $('#fReset').addEventListener('click', () => {
            $('#fKeyword').value = '';
            $('#fMin').value = '';
            $('#fMax').value = '';
            load(0);
        });
        $('#fKeyword').addEventListener('keydown', (event) => {
            if (event.key === 'Enter') load(0);
        });
        await load(0);
    }

    /* ---------------- 页面：商品详情 ---------------- */

    /** 按品类生成更丰富的图文详情，避免只有一长条文字 */
    const CATEGORY_COPY = {
        '电子产品': {
            intro: '从选材到装配都经过细致打磨，接口稳固、反应灵敏，日常通勤、办公与休闲场景都能轻松应对。',
            features: [
                ['稳定好用', '连接稳定、响应灵敏，长时间使用依旧顺手，配件齐全，到手即可上手。'],
                ['轻便随身', '机身轻巧不占空间，通勤、出差、旅行都能随手带走。'],
                ['安心售后', '现货发出，包装严实，收到有问题可联系售后处理。']
            ]
        },
        '服装': {
            intro: '面料柔软亲肤，版型利落百搭，做工细致、走线牢固，日常穿搭轻松得体。',
            features: [
                ['亲肤面料', '触感柔软、透气舒适，贴身穿着也没有负担。'],
                ['合身版型', '剪裁利落不挑身材，单穿或内搭都好看。'],
                ['日常百搭', '通勤、约会、休闲都能搭，洗后不易变形。']
            ]
        },
        '鞋包': {
            intro: '用料扎实、细节到位，兼顾舒适度与耐用性，出门随身搭配更省心。',
            features: [
                ['舒适脚感', '鞋底柔软有弹性，长时间行走也不易累脚。'],
                ['耐磨耐脏', '材质结实、打理方便，日常使用更耐用。'],
                ['轻便出行', '重量适中，通勤逛街都能轻松携带。']
            ]
        },
        '日用品': {
            intro: '居家常备的好物，规格实在、用量实在，包装规整，收纳和使用都方便。',
            features: [
                ['实用耐用', '选材安全，做工扎实，满足日常高频使用需求。'],
                ['规格实在', '分量充足，按需取用不浪费，家庭装更划算。'],
                ['居家常备', '客厅、厨房、卫生间都能用，收纳不占地方。']
            ]
        },
        '食品': {
            intro: '挑选优质原料，口味稳定、包装严实，开袋即食，日常解馋或分享都合适。',
            features: [
                ['精选原料', '原料讲究，口感稳定，吃起来更放心。'],
                ['独立包装', '密封性好，便于保存，随开随吃。'],
                ['分享装', '分量充足，追剧、办公、聚会都能一起分享。']
            ]
        },
        '水果': {
            intro: '产地直采，应季挑选，果形饱满、新鲜多汁，到手即可享用。',
            features: [
                ['产地直发', '从产地直接发出，减少中间环节，更新鲜。'],
                ['精挑细选', '逐颗筛选，成熟度和品相都有保障。'],
                ['鲜甜多汁', '口感清甜、汁水充足，适合全家一起吃。']
            ]
        },
        '美妆护肤': {
            intro: '配方温和、质地清爽，日常护理用起来舒适，吸收快、不黏腻。',
            features: [
                ['温和配方', '成分温和，适合日常使用，敏感肌也放心。'],
                ['清爽吸收', '质地轻盈，涂抹后不黏腻，妆前使用也服帖。'],
                ['日常护理', '早晚都能用，长期坚持肤感更稳定。']
            ]
        },
        '家居家纺': {
            intro: '材质厚实有质感，花色简约耐看，布置好之后整个房间都更整洁温馨。',
            features: [
                ['质感用料', '摸起来厚实柔软，做工工整、走线牢固。'],
                ['简洁百搭', '风格简约，适配多种家居装修，摆放更美观。'],
                ['方便打理', '日常清洁简单，长期使用依旧整洁如新。']
            ]
        },
        '默认': {
            intro: '品质好物，选材讲究、做工细致，适合日常使用。',
            features: [
                ['品质选材', '用料扎实，细节处理到位，用起来更放心。'],
                ['简洁设计', '外观大方，适配多种使用场景。'],
                ['售后无忧', '现货速发，收到有问题可联系客服处理。']
            ]
        }
    };

    function buildProductDescription(product) {
        const copy = CATEGORY_COPY[product.category] || CATEGORY_COPY['默认'];
        const name = cleanProductName(product.name);
        const desc = product.description || copy.intro;
        const paragraphs = desc.split(/[。；;]\s*/).map((s) => s.trim()).filter(Boolean);
        return `
            <section class="detail-desc-block">
                <h2 class="section-title">商品详情</h2>
                <div class="desc-text">
                    <h3>${esc(name)}</h3>
                    ${paragraphs.map((p) => `<p>${esc(p)}。</p>`).join('')}
                </div>
                <div class="feature-stack">
                    ${copy.features.map((f, i) => `
                        <div class="feature-card">
                            <span class="feature-no">0${i + 1}</span>
                            <div class="feature-text"><strong>${esc(f[0])}</strong><p>${esc(f[1])}</p></div>
                        </div>`).join('')}
                </div>
                <div class="service-row"><span>正品保障</span><span>现货速发</span><span>7 天无理由</span><span>售后无忧</span></div>
            </section>`;
    }

    async function renderProduct(id) {
        view.innerHTML = '<div class="empty">正在加载商品详情…</div>';
        try {
            const product = await api('/api/product/' + encodeURIComponent(id));
            const options = parseSpecOptions(product);
            let selected = options[0].label;
            const selectedOption = () => (options.find((o) => o.label === selected) || options[0]);
            const selectedPrice = () => selectedOption().price;
            const selectedStock = () => {
                const o = selectedOption();
                return o.stock ?? product.stock ?? 0;
            };

            view.innerHTML = `
                <a class="back-link" href="#/products">← 返回商品列表</a>
                <div class="detail">
                    <div class="detail-img">
                        <img src="${esc(product.imgUrl || '/images/default-product.svg')}" alt="${esc(cleanProductName(product.name))}">
                    </div>
                    <div class="detail-info">
                        <span class="tag">${esc(product.category || '精选')}</span>
                        <h1>${esc(cleanProductName(product.name))}</h1>
                        <div class="price" id="detailPrice">${money(selectedPrice())}</div>
                        <div class="spec-group" id="specGroup">
                            ${options.map((o) => `
                                <button type="button" class="spec-opt ${o.label === selected ? 'active' : ''}"
                                    data-label="${esc(o.label)}">${esc(o.label)}</button>`).join('')}
                        </div>
                        <p class="stock" id="detailStock"></p>
                        <div class="buy-row">
                            <label>数量<input id="detailQty" type="number" min="1" value="1"></label>
                        </div>
                        <div class="detail-subtotal">小计：<strong id="detailSubtotal">${money(selectedPrice())}</strong></div>
                        <div class="detail-actions">
                            <button class="btn btn-primary" id="detailAdd">加入购物车</button>
                            <button class="btn btn-accent" id="detailBuy">立即购买</button>
                        </div>
                    </div>
                </div>
                ${buildProductDescription(product)}
                <section class="detail-params">
                    <h2>商品参数</h2>
                    <div class="param-grid">
                        <div class="param-item"><span class="k">分类</span><span class="v">${esc(product.category || '精选')}</span></div>
                        <div class="param-item"><span class="k">规格</span><span class="v">${options.map((o) => esc(o.label)).join(' / ')}</span></div>
                        <div class="param-item"><span class="k">编号</span><span class="v">NO.${product.id}</span></div>
                    </div>
                </section>
                <section class="section recommend-section">
                    <h2 class="section-title">为您推荐</h2>
                    <div class="grid" id="recommendGrid"><div class="empty">正在加载推荐商品…</div></div>
                </section>`;

            const refreshStock = () => {
                const stock = selectedStock();
                const soldOut = stock === 0;
                const stockEl = $('#detailStock');
                stockEl.textContent = soldOut ? '已售罄' : '库存 ' + stock + ' 件';
                stockEl.classList.toggle('zero', soldOut);
                const qty = $('#detailQty');
                qty.max = stock || 1;
                if (Number(qty.value) > stock) qty.value = Math.max(1, stock || 1);
                $('#detailAdd').disabled = soldOut;
                $('#detailBuy').disabled = soldOut;
            };

            $('#specGroup').querySelectorAll('.spec-opt').forEach((btn) => {
                btn.addEventListener('click', () => {
                    selected = btn.dataset.label;
                    $('#specGroup').querySelectorAll('.spec-opt')
                        .forEach((b) => b.classList.toggle('active', b === btn));
                    $('#detailPrice').textContent = money(selectedPrice());
                    refreshStock();
                    refreshSubtotal();
                });
            });

            const currentQty = () => Math.max(1, Number($('#detailQty').value) || 1);
            const refreshSubtotal = () => {
                $('#detailSubtotal').textContent = money(selectedPrice() * currentQty());
            };
            $('#detailQty').addEventListener('input', refreshSubtotal);
            refreshStock();

            $('#detailAdd').addEventListener('click', () => addToCart(product.id, currentQty(), false, selected));
            $('#detailBuy').addEventListener('click', async () => {
                if (!state.token) { openAuth('login'); return; }
                try {
                    const order = await api('/api/orders/buy-now', {
                        method: 'POST',
                        body: { productId: Number(product.id), specLabel: selected, quantity: currentQty() }
                    });
                    toast('下单成功：' + order.orderNo, 'ok');
                    await refreshCartCount();
                    location.hash = '#/orders';
                    render();
                } catch (error) {
                    toast(error.message, 'err');
                }
            });

            // 同类推荐
            try {
                const recs = await api('/api/product/' + encodeURIComponent(id) + '/recommend?size=6');
                $('#recommendGrid').innerHTML = (recs && recs.length)
                    ? recs.map(productCard).join('')
                    : '<div class="empty">暂无推荐商品</div>';
            } catch (error) {
                $('#recommendGrid').innerHTML = '<div class="empty">推荐商品加载失败</div>';
            }
        } catch (error) {
            view.innerHTML = '<div class="empty">商品加载失败：' + esc(error.message) + '</div>';
        }
    }

    /* ---------------- 页面：购物车 ---------------- */

    async function renderCart() {
        if (!state.token) {
            view.innerHTML = `
                <div class="page-head"><div><h1>购物车</h1></div></div>
                <div class="empty">请先登录后再查看购物车<br><br>
                    <button class="btn btn-primary" onclick="document.getElementById('loginBtn').click()">去登录</button></div>`;
            return;
        }
        view.innerHTML = '<div class="empty">正在加载购物车…</div>';
        try {
            const items = await api('/api/cart');
            if (!items.length) {
                view.innerHTML = `
                    <div class="page-head"><div><h1>购物车</h1></div></div>
                    <div class="empty">购物车还是空的，去挑几件喜欢的商品吧<br><br>
                        <a class="btn btn-primary" href="#/products">去购物</a></div>`;
                return;
            }
            const total = items.reduce((sum, item) => sum + Number(item.subtotal || 0), 0);
            view.innerHTML = `
                <div class="page-head"><div><h1>购物车</h1><p>勾选需要的商品后结算，未勾选的商品会保留</p></div></div>
                <div class="cart-toolbar">
                    <label class="check-all"><input type="checkbox" id="checkAll" checked> 全选</label>
                    <span>共 ${items.length} 种商品</span>
                </div>
                <div class="list">
                    ${items.map((item, idx) => `
                        <div class="list-item">
                            <input type="checkbox" class="cart-check" data-id="${item.id}" checked>
                            <img class="list-item-img" src="${esc(item.imgUrl || '/images/default-product.svg')}" alt="">
                            <div class="list-item-main">
                                <h3>${esc(cleanProductName(item.productName))}</h3>
                                ${item.spec ? `<p class="list-item-spec">${esc(item.spec)}</p>` : ''}
                                <p class="list-item-price">${money(item.price)} × ${item.quantity}</p>
                            </div>
                            <div class="qty">
                                <input type="number" min="1" max="${item.stock ?? 1}" value="${item.quantity}" id="qty-${idx}">
                                <button class="btn btn-outline btn-sm" data-update="${item.productId}" data-idx="${idx}" data-spec="${esc(item.spec || '')}">修改</button>
                            </div>
                            <button class="btn btn-danger-outline btn-sm" data-remove="${item.productId}" data-idx="${idx}" data-spec="${esc(item.spec || '')}">删除</button>
                            <strong class="price">${money(item.subtotal)}</strong>
                        </div>`).join('')}
                </div>
                <div class="summary">
                    <div class="total">已选合计：<strong id="selectedTotal">${money(total)}</strong></div>
                    <button class="btn btn-accent" id="checkoutBtn">结算所选商品</button>
                </div>`;
            const checks = [...view.querySelectorAll('.cart-check')];
            const refreshSelectedTotal = () => {
                const ids = checks.filter((c) => c.checked).map((c) => Number(c.dataset.id));
                const sum = items.filter((i) => ids.includes(i.id))
                    .reduce((s, i) => s + Number(i.subtotal || 0), 0);
                $('#selectedTotal').textContent = money(sum);
            };
            checks.forEach((c) => c.addEventListener('change', refreshSelectedTotal));
            $('#checkAll').addEventListener('change', (event) => {
                checks.forEach((c) => { c.checked = event.target.checked; });
                refreshSelectedTotal();
            });
            view.querySelectorAll('[data-update]').forEach((btn) => {
                btn.addEventListener('click', async () => {
                    const input = $('#qty-' + btn.dataset.idx);
                    const spec = encodeURIComponent(btn.dataset.spec || '');
                    try {
                        await api('/api/cart/items/' + btn.dataset.update + '?quantity=' + encodeURIComponent(input.value) + '&specLabel=' + spec, { method: 'PUT' });
                        toast('数量已更新', 'ok');
                        await refreshCartCount();
                        renderCart();
                    } catch (error) { toast(error.message, 'err'); }
                });
            });
            view.querySelectorAll('[data-remove]').forEach((btn) => {
                btn.addEventListener('click', async () => {
                    const spec = encodeURIComponent(btn.dataset.spec || '');
                    try {
                        await api('/api/cart/items/' + btn.dataset.remove + '?specLabel=' + spec, { method: 'DELETE' });
                        toast('已移除', 'ok');
                        await refreshCartCount();
                        renderCart();
                    } catch (error) { toast(error.message, 'err'); }
                });
            });
            $('#checkoutBtn').addEventListener('click', async () => {
                const itemIds = checks.filter((c) => c.checked).map((c) => Number(c.dataset.id));
                if (!itemIds.length) {
                    toast('请先选择要结算的商品', 'err');
                    return;
                }
                try {
                    const order = await api('/api/orders/selected', { method: 'POST', body: { itemIds } });
                    toast('下单成功：' + order.orderNo, 'ok');
                    await refreshCartCount();
                    location.hash = '#/orders';
                    render();
                } catch (error) { toast(error.message, 'err'); }
            });
        } catch (error) {
            view.innerHTML = '<div class="empty">加载失败：' + esc(error.message) + '</div>';
        }
    }

    /* ---------------- 页面：我的订单 ---------------- */

    async function renderOrders() {
        if (!state.token) {
            view.innerHTML = `<div class="page-head"><div><h1>我的订单</h1></div></div>
                <div class="empty">请先登录后再查看订单<br><br>
                    <button class="btn btn-primary" onclick="document.getElementById('loginBtn').click()">去登录</button></div>`;
            return;
        }
        view.innerHTML = '<div class="empty">正在加载订单…</div>';
        try {
            const orders = await api('/api/orders');
            if (!orders.length) {
                view.innerHTML = `<div class="page-head"><div><h1>我的订单</h1></div></div>
                    <div class="empty">还没有订单，去下单试试吧<br><br>
                        <a class="btn btn-primary" href="#/products">去购物</a></div>`;
                return;
            }
            const statusMap = { CREATED: '待发货', PAID: '已支付', DONE: '已完成', CANCELLED: '已取消' };
            view.innerHTML = `
                <div class="page-head"><div><h1>我的订单</h1><p>共 ${orders.length} 笔订单</p></div></div>
                <div class="list">
                    ${orders.map((order) => `
                        <div class="order-card">
                            <div class="order-head">
                                <div>
                                    <div class="order-no">订单编号：${esc(order.orderNo)}</div>
                                    <div class="order-time">下单时间：${formatTime(order.createdAt)}</div>
                                </div>
                                <div class="order-head-right">
                                    <span class="status">${esc(statusMap[order.status] || order.status || '待发货')}</span>
                                    <strong class="price">${money(order.totalAmount)}</strong>
                                    ${order.status === 'CREATED'
                                        ? `<button class="btn btn-danger-outline btn-sm" data-cancel="${esc(order.orderNo)}">取消订单</button>`
                                        : ''}
                                </div>
                            </div>
                            ${order.items.map((item) => `
                                <div class="order-item">
                                    <img class="order-item-img" src="${esc(item.imgUrl || '/images/default-product.svg')}" alt="">
                                    <div class="order-item-main">
                                        <h3>${esc(cleanProductName(item.productName))}</h3>
                                        ${item.spec ? `<p class="order-item-spec">${esc(item.spec)}</p>` : ''}
                                        <span class="after-sale">现货速发</span>
                                    </div>
                                    <div class="order-item-price">
                                        <strong>${money(item.price)}</strong>
                                        <span>× ${item.quantity}</span>
                                    </div>
                                </div>`).join('')}
                            ${order.receiver ? `<div class="order-address">收货：${esc(order.receiver)}　${esc(order.phone || '')}　${esc(order.region || '')} ${esc(order.detail || '')}</div>` : ''}
                        </div>`).join('')}
                </div>`;

            view.querySelectorAll('[data-cancel]').forEach((btn) => {
                btn.addEventListener('click', async () => {
                    const orderNo = btn.dataset.cancel;
                    if (!window.confirm('确定取消该订单吗？取消后库存将退回商品库存。')) return;
                    try {
                        await api('/api/orders/' + encodeURIComponent(orderNo) + '/cancel', { method: 'PUT' });
                        toast('订单已取消，库存已退回', 'ok');
                        await refreshCartCount();
                        renderOrders();
                    } catch (error) {
                        toast(error.message, 'err');
                    }
                });
            });
        } catch (error) {
            view.innerHTML = '<div class="empty">加载失败：' + esc(error.message) + '</div>';
        }
    }

    /* ---------------- 页面：个人中心 ---------------- */

    async function renderCenter() {
        if (!state.token) {
            view.innerHTML = `<div class="page-head"><div><h1>个人中心</h1></div></div>
                <div class="empty">请先登录后再查看个人中心<br><br>
                    <button class="btn btn-primary" onclick="document.getElementById('loginBtn').click()">去登录</button></div>`;
            return;
        }
        view.innerHTML = '<div class="empty">正在加载个人中心…</div>';
        try {
            const [orders, cart, addressRes] = await Promise.all([
                api('/api/orders'), api('/api/cart'),
                api('/api/address').catch(() => [])
            ]);
            const addresses = addressRes || [];
            const user = state.user || {};
            const nickname = user.nickname || user.username || '用户';
            const created = orders.filter((o) => o.status === 'CREATED').length;
            const paid = orders.filter((o) => o.status === 'PAID').length;
            const done = orders.filter((o) => o.status === 'DONE').length;
            const cancelled = orders.filter((o) => o.status === 'CANCELLED').length;
            const defaultAddr = addresses.find((a) => a.isDefault) || addresses[0];
            const addrLine = defaultAddr
                ? `<p class="profile-address">${esc(`${defaultAddr.receiver}　${defaultAddr.phone}　${defaultAddr.region || ''} ${defaultAddr.detail || ''}`)}</p>`
                : '';
            const avatarHtml = user.avatar
                ? `<img src="${esc(user.avatar)}" alt="头像">`
                : esc(nickname.slice(0, 1));
            view.innerHTML = `
                <div class="page-head"><div><h1>个人中心</h1><p>欢迎回来，${esc(nickname)}</p></div></div>
                <section class="panel profile-card">
                    <div class="profile-main">
                        <div class="profile-avatar">${avatarHtml}</div>
                        <div class="profile-info">
                            <h2>${esc(nickname)}</h2>
                            ${addrLine}
                        </div>
                        <div class="profile-actions">
                            <button class="btn btn-outline btn-sm" id="editProfileBtn">编辑资料</button>
                            <button class="btn btn-outline btn-sm" id="editPasswordBtn">修改密码</button>
                            <button class="btn btn-outline btn-sm" id="editAddressBtn">收货地址</button>
                        </div>
                    </div>
                </section>
                <section class="center-grid">
                    <a class="center-tile" href="#/cart"><span class="tile-mark">付款</span><strong>待付款</strong><em>${cart.length}</em></a>
                    <a class="center-tile" href="#/orders"><span class="tile-mark">发货</span><strong>待发货</strong><em>${created}</em></a>
                    <a class="center-tile" href="#/products"><span class="tile-mark">逛逛</span><strong>继续购物</strong><em>GO</em></a>
                </section>
                <section class="panel center-orders">
                    <div class="section-head"><h2 class="section-title">最近订单</h2><a href="#/orders" class="section-link">查看全部 →</a></div>
                    ${orders.length ? orders.slice(0, 3).map((o) => `
                        <div class="center-order-line">
                            <span class="order-no">${esc(o.orderNo)}</span>
                            <span class="order-time">${formatTime(o.createdAt)}</span>
                            <span class="status">${esc({ CREATED: '待发货', PAID: '待收货', DONE: '已完成', CANCELLED: '已取消' }[o.status] || o.status)}</span>
                            <strong>${money(o.totalAmount)}</strong>
                        </div>`).join('') : '<div class="empty">还没有订单，去挑几件喜欢的商品吧</div>'}
                </section>`;
            $('#editProfileBtn').addEventListener('click', openProfile);
            $('#editPasswordBtn').addEventListener('click', openPassword);
            $('#editAddressBtn').addEventListener('click', openAddress);
        } catch (error) {
            view.innerHTML = '<div class="empty">加载失败：' + esc(error.message) + '</div>';
        }
    }

    /* ---------------- 页面：特惠活动 ---------------- */

    function seckillCard(product) {
        const stock = product.stock ?? 0;
        const soldOut = stock === 0;
        return `
            <article class="product-card seck-card">
                <a class="product-img" href="#/product/${product.id}">
                    <img src="${esc(product.imgUrl || '/images/default-product.svg')}" alt="${esc(cleanProductName(product.name))}" loading="lazy">
                    <span class="seck-flag">限时秒杀</span>
                </a>
                <div class="product-body">
                    <span class="tag">${esc(product.category || '精选')}</span>
                    <h3 class="product-name">${esc(cleanProductName(product.name))}</h3>
                    <div class="product-meta">
                        <span class="price"><small>¥</small>${Number(product.price || 0).toFixed(2)}</span>
                        <span class="stock ${soldOut ? 'zero' : ''}">${soldOut ? '已抢光' : '库存 ' + stock}</span>
                    </div>
                    <button class="btn btn-accent btn-sm seck-grab" data-seckill="${product.id}" ${soldOut ? 'disabled' : ''}>
                        ${soldOut ? '已抢光' : '立即抢购'}
                    </button>
                </div>
            </article>`;
    }

    async function grabSeckill(productId) {
        if (!state.token) { openAuth('login'); return; }
        try {
            const r = await api('/api/seckill/' + productId, { method: 'POST' });
            toast(r || '抢购成功，订单生成中', 'ok');
            const current = $('#skProductId');
            if (current) await loadSeckillStats(current.value);
        } catch (error) {
            toast(error.message, 'err');
        }
    }

    /** 管理员活动数据面板 */
    async function loadSeckillStats(productId) {
        const box = $('#skStats');
        if (!box || !productId) return;
        try {
            const s = await api('/api/seckill/stats/' + productId);
            box.innerHTML = `
                <div class="verify-item"><span>商品</span><strong>${esc(cleanProductName(s.productName))}</strong></div>
                <div class="verify-item"><span>活动剩余库存</span><strong class="${s.redisPreStock === 0 ? 'danger' : ''}">${s.redisPreStock}</strong></div>
                <div class="verify-item"><span>商品库存</span><strong>${s.dbStock}</strong></div>
                <div class="verify-item"><span>抢购成功订单</span><strong class="ok-text">${s.seckillOrderCount}</strong></div>
                <div class="verify-item"><span>抢购记录数</span><strong>${s.mqMessageCount}</strong></div>`;
        } catch (error) {
            box.innerHTML = '<div class="empty">活动数据加载失败：' + esc(error.message) + '</div>';
        }
    }

    function startCountdown(onNewBatch) {
        const el = $('#skCountdown');
        if (!el) return;
        let lastHour = new Date().getHours();
        const tick = () => {
            const now = new Date();
            if (now.getHours() !== lastHour) {
                lastHour = now.getHours();
                if (onNewBatch) onNewBatch();
            }
            const target = new Date(now);
            target.setHours(now.getHours() + 1, 0, 0, 0);
            const diff = Math.max(0, target - now);
            const h = String(Math.floor(diff / 3600000)).padStart(2, '0');
            const m = String(Math.floor((diff % 3600000) / 60000)).padStart(2, '0');
            const s = String(Math.floor((diff % 60000) / 1000)).padStart(2, '0');
            el.innerHTML = `<span>${h}</span><i>:</i><span>${m}</span><i>:</i><span>${s}</span>`;
        };
        tick();
        if (window.__skTimer) clearInterval(window.__skTimer);
        window.__skTimer = setInterval(tick, 1000);
    }

    function renderSeckill() {
        const isAdmin = state.user && state.user.role === 'ADMIN';
        view.innerHTML = `
            <section class="seckill-hero">
                <div class="seckill-hero-copy">
                    <span class="banner-eyebrow">FLASH SALE · 每日限时专场</span>
                    <h1>限时秒杀 <em>专享价</em></h1>
                    <p>精选好物限量放价，先到先得。</p>
                    <div class="countdown-wrap">
                        <span>本场结束倒计时</span>
                        <div class="countdown" id="skCountdown"><span>00</span><i>:</i><span>00</span><i>:</i><span>00</span></div>
                    </div>
                </div>
            </section>
            <section class="section">
                <div class="section-head">
                    <div><h2 class="section-title">今日特惠商品</h2></div>
                </div>
                <div class="grid" id="skGrid"><div class="empty">正在加载商品…</div></div>
            </section>
            <details class="admin-tool" ${isAdmin ? '' : 'hidden'}>
                <summary>活动管理（仅管理员）</summary>
                <div class="panel">
                    <h2>活动管理</h2>
                    <p class="panel-desc">设置活动商品与库存后发起抢购，结束后可查看活动结果。</p>
                    <div class="form-grid">
                        <label>商品 ID<input id="skProductId" type="number" value="1" min="1"></label>
                        <label>活动库存<input id="skStock" type="number" value="10" min="0"></label>
                        <label>抢购次数<select id="skCount">
                            <option value="10">10 次</option>
                            <option value="100">100 次</option>
                            <option value="1000">1000 次</option>
                            <option value="10000" selected>10000 次</option>
                        </select></label>
                    </div>
                    <div class="form-actions">
                        <button class="btn btn-outline" id="skInit">设置活动库存</button>
                        <button class="btn btn-accent" id="skStart">开始抢购测试</button>
                        <button class="btn btn-outline" id="skRefresh">刷新活动数据</button>
                    </div>
                    <div class="progress"><div id="skProgress"></div></div>
                    <div class="stat-row">
                        <div class="stat-box"><strong id="skQueued">0</strong><span>抢购成功</span></div>
                        <div class="stat-box"><strong id="skSoldout">0</strong><span>已售罄 / 重复</span></div>
                        <div class="stat-box"><strong id="skFailed">0</strong><span>其他失败</span></div>
                    </div>
                    <div class="result-box" id="skResult">准备就绪。建议流程：设置活动库存 → 选择抢购次数 → 开始抢购测试 → 查看活动数据。</div>
                    <div class="verify-grid" id="skStats"></div>
                    <p class="verify-note">活动结束标志：活动剩余库存为 0，商品库存减少 10，抢购成功订单 10 笔，抢购记录 10 条。</p>
                </div>
            </details>`;

        // 每场倒计时结束自动换一批商品，仅更换展示列表，不影响管理员压测指定的商品
        let skBatch = 0;
        async function loadSeckillProducts() {
            try {
                const data = await api('/api/product?page=' + skBatch + '&size=12');
                const list = data && data.content ? data.content : [];
                const grid = $('#skGrid');
                if (!grid) return;
                grid.innerHTML = list.map(seckillCard).join('') || '<div class="empty">暂无特惠商品</div>';
                grid.querySelectorAll('[data-seckill]').forEach((btn) =>
                    btn.addEventListener('click', () => grabSeckill(btn.dataset.seckill)));
            } catch (error) {
                $('#skGrid').innerHTML = '<div class="empty">商品加载失败：' + esc(error.message) + '</div>';
            }
        }

        startCountdown(() => {
            skBatch = (skBatch + 1) % 20;
            loadSeckillProducts();
            toast('本场结束，已换上一批特惠商品', 'ok');
        });
        loadSeckillProducts();

        if (!isAdmin) return;

        $('#skInit').addEventListener('click', async () => {
            const productId = $('#skProductId').value;
            const stock = $('#skStock').value;
            try {
                await api('/api/seckill/init/' + productId + '?stock=' + encodeURIComponent(stock), { method: 'POST' });
                $('#skResult').className = 'result-box ok';
                $('#skResult').textContent = '活动库存已设置为 ' + stock + '，可以开始抢购测试。';
                toast('初始化成功', 'ok');
                await loadSeckillStats(productId);
            } catch (error) { toast(error.message, 'err'); }
        });

        $('#skRefresh').addEventListener('click', async () => {
            await loadSeckillStats($('#skProductId').value);
            toast('活动数据已刷新', 'ok');
        });

        $('#skStart').addEventListener('click', async () => {
            if (!state.token) { openAuth('login'); return; }
            const productId = $('#skProductId').value;
            const total = Number($('#skCount').value);
            const button = $('#skStart');
            button.disabled = true;
            let queued = 0, soldout = 0, failed = 0, seq = 0;
            $('#skResult').className = 'result-box';
            $('#skResult').textContent = '正在发起 ' + total + ' 次抢购…';
            const batchSize = 200;
            const startedAt = Date.now();
            for (let sent = 0; sent < total; sent += batchSize) {
                const size = Math.min(batchSize, total - sent);
                const batch = Array.from({ length: size }, () => {
                    const nonce = 'sk' + productId + '-' + Date.now() + '-' + (seq++) + '-' + Math.random().toString(36).slice(2, 8);
                    return api('/api/seckill/stress/' + productId + '?nonce=' + encodeURIComponent(nonce), { method: 'POST' })
                        .then(() => 'ok').catch((e) => e.message);
                });
                const results = await Promise.allSettled(batch);
                results.forEach((item) => {
                    const value = item.status === 'fulfilled' ? item.value : item.reason;
                    if (value === 'ok') queued++;
                    else if (String(value).includes('售罄') || String(value).includes('重复')) soldout++;
                    else failed++;
                });
                const done = Math.min(sent + size, total);
                $('#skProgress').style.width = (done / total * 100).toFixed(1) + '%';
                $('#skQueued').textContent = String(queued);
                $('#skSoldout').textContent = String(soldout);
                $('#skFailed').textContent = String(failed);
            }
            const cost = ((Date.now() - startedAt) / 1000).toFixed(1);
            button.disabled = false;
            $('#skResult').className = 'result-box ok';
            $('#skResult').textContent = '抢购测试完成（耗时 ' + cost + 's）：发起 ' + total + ' 次，抢购成功 '
                + queued + '，已售罄/重复 ' + soldout + '，其他失败 ' + failed + '。';
            await loadSeckillStats(productId);
            toast('抢购测试完成，请查看活动数据', 'ok');
        });
    }

    /* ---------------- 页面：管理后台 ---------------- */

    async function renderAdmin() {
        if (!state.user || state.user.role !== 'ADMIN') {
            view.innerHTML = `<div class="page-head"><div><h1>管理后台</h1></div></div>
                <div class="empty">仅管理员可访问。请使用 admin / admin123 登录。</div>`;
            return;
        }
        view.innerHTML = `
            <div class="page-head"><div><h1>管理后台</h1><p>商品与库存管理</p></div></div>
            <section class="panel">
                <h2>新增商品</h2>
                <div class="form-grid">
                    <label>名称<input id="aName" placeholder="商品名称"></label>
                    <label>分类<select id="aCategory"></select></label>
                </div>
                <div class="spec-editor">
                    <div class="spec-editor-head">
                        <span>规格选项</span>
                        <button type="button" class="btn btn-outline btn-sm" id="addSpecRow">添加规格</button>
                    </div>
                    <div id="specRows"></div>
                </div>
                <div class="form-grid" style="margin-top:14px">
                    <label style="grid-column:1/-1">描述<input id="aDesc" placeholder="商品描述"></label>
                </div>
                <div class="upload-row">
                    <img id="aImgPreview" class="upload-preview" hidden alt="商品图片预览">
                    <label class="btn btn-outline btn-sm upload-btn">
                        上传商品图片
                        <input type="file" id="aImgFile" accept="image/*" hidden>
                    </label>
                    <span class="upload-tip">支持 jpg / png / webp / gif / svg，不超过 5MB</span>
                </div>
                <div class="form-actions"><button class="btn btn-primary" id="aAdd">新增商品</button></div>
                <div class="result-box" id="aResult">操作结果会显示在这里。</div>
            </section>
            <section class="panel">
                <h2>修改规格价格 / 库存</h2>
                <div class="form-grid">
                    <label>商品 ID<input id="uId" type="number" value="1" min="1"></label>
                    <div class="form-actions" style="align-self:end"><button class="btn btn-outline" id="uLoad">加载商品规格</button></div>
                </div>
                <div id="uSpecRows"></div>
                <div class="form-actions">
                    <button class="btn btn-primary" id="uUpdate">保存修改</button>
                </div>
                <div class="result-box" id="uResult">操作结果会显示在这里。</div>
            </section>`;

        try {
            const cats = await loadCategories();
            const sel = $('#aCategory');
            const placeholder = document.createElement('option');
            placeholder.value = '';
            placeholder.textContent = '请选择分类';
            sel.appendChild(placeholder);
            cats.forEach((cat) => {
                const opt = document.createElement('option');
                opt.value = cat;
                opt.textContent = cat;
                sel.appendChild(opt);
            });
        } catch (error) { /* 分类加载失败不阻断后台 */ }

        function addSpecRow(label = '', price = '', stock = '') {
            const row = document.createElement('div');
            row.className = 'spec-row';
            row.innerHTML = `
                <input class="spec-label" placeholder="规格名，如 黑色 / M 码 / 500g" value="${esc(label)}">
                <input class="spec-price" type="number" step="0.01" placeholder="价格" value="${price}">
                <input class="spec-stock" type="number" min="0" placeholder="库存" value="${stock}">
                <button type="button" class="spec-remove" title="删除该行">×</button>`;
            row.querySelector('.spec-remove').addEventListener('click', () => {
                const rows = $('#specRows').querySelectorAll('.spec-row');
                if (rows.length > 1) row.remove();
            });
            $('#specRows').appendChild(row);
        }
        addSpecRow();
        $('#addSpecRow').addEventListener('click', () => addSpecRow());

        let aImgUrl = '';
        $('#aImgFile').addEventListener('change', async (event) => {
            const file = event.target.files && event.target.files[0];
            if (!file) return;
            const formData = new FormData();
            formData.append('file', file);
            try {
                const data = await api('/api/upload', { method: 'POST', body: formData });
                aImgUrl = data.imgUrl;
                const preview = $('#aImgPreview');
                preview.src = aImgUrl;
                preview.hidden = false;
                toast('图片上传成功', 'ok');
            } catch (error) {
                toast(error.message, 'err');
            }
        });

        $('#aAdd').addEventListener('click', async () => {
            try {
                const specRows = [...$('#specRows').querySelectorAll('.spec-row')];
                const specOptions = specRows.map((r) => ({
                    label: r.querySelector('.spec-label').value.trim(),
                    price: Number(r.querySelector('.spec-price').value) || 0,
                    stock: Number(r.querySelector('.spec-stock').value) || 0
                })).filter((o) => o.label);
                const totalStock = specOptions.reduce((s, o) => s + o.stock, 0);
                const basePrice = specOptions[0] ? specOptions[0].price : 0;
                const product = await api('/api/product', {
                    method: 'POST',
                    body: {
                        name: $('#aName').value.trim(),
                        price: basePrice,
                        stock: totalStock,
                        category: $('#aCategory').value.trim(),
                        spec: specOptions[0] ? specOptions[0].label : '',
                        description: $('#aDesc').value.trim(),
                        imgUrl: aImgUrl || null,
                        specOptions: specOptions.length ? JSON.stringify(specOptions) : null
                    }
                });
                $('#aResult').className = 'result-box ok';
                $('#aResult').textContent = '新增成功，商品 ID：' + product.id;
                toast('新增成功', 'ok');
            } catch (error) {
                $('#aResult').className = 'result-box error';
                $('#aResult').textContent = error.message;
                toast(error.message, 'err');
            }
        });

        let uCurrent = null;
        $('#uLoad').addEventListener('click', async () => {
            const id = $('#uId').value;
            if (!id) { toast('请输入商品 ID', 'err'); return; }
            try {
                uCurrent = await api('/api/product/' + id);
                const opts = parseSpecOptions(uCurrent);
                $('#uSpecRows').innerHTML = opts.map((o) => `
                    <div class="spec-row u-spec-row" data-label="${esc(o.label)}">
                        <span class="u-spec-label">${esc(o.label)}</span>
                        <div class="u-field"><label>价格</label><input class="u-price" type="number" step="0.01" value="${Number(o.price || 0)}"></div>
                        <div class="u-field"><label>库存</label><input class="u-stock" type="number" min="0" value="${o.stock ?? uCurrent.stock ?? 0}"></div>
                    </div>`).join('');
                $('#uResult').className = 'result-box';
                $('#uResult').textContent = '已加载 ' + opts.length + ' 个规格，可修改价格与库存后保存。';
            } catch (error) {
                toast(error.message, 'err');
            }
        });

        $('#uUpdate').addEventListener('click', async () => {
            if (!uCurrent) { toast('请先加载商品规格', 'err'); return; }
            try {
                const rows = [...$('#uSpecRows').querySelectorAll('.u-spec-row')];
                const specOptions = rows.map((r) => ({
                    label: r.dataset.label,
                    price: Number(r.querySelector('.u-price').value) || 0,
                    stock: Number(r.querySelector('.u-stock').value) || 0
                }));
                const totalStock = specOptions.reduce((s, o) => s + o.stock, 0);
                const body = Object.assign({}, uCurrent);
                body.price = specOptions[0] ? specOptions[0].price : uCurrent.price;
                body.stock = totalStock;
                body.specOptions = JSON.stringify(specOptions);
                await api('/api/product', { method: 'PUT', body });
                uCurrent = await api('/api/product/' + uCurrent.id);
                $('#uResult').className = 'result-box ok';
                $('#uResult').textContent = '保存成功：共 ' + specOptions.length + ' 个规格，总库存 ' + totalStock + ' 件。';
                toast('更新成功', 'ok');
            } catch (error) {
                $('#uResult').className = 'result-box error';
                $('#uResult').textContent = error.message;
                toast(error.message, 'err');
            }
        });
    }

    /* ---------------- 路由 ---------------- */

    function currentRoute() {
        const hash = location.hash || '#/home';
        const path = hash.replace(/^#\//, '').split('?')[0];
        const parts = path.split('/');
        return { name: parts[0] || 'home', param: parts[1] };
    }

    function render() {
        const route = currentRoute();
        if (window.__skTimer) { clearInterval(window.__skTimer); window.__skTimer = null; }
        document.querySelectorAll('.nav a').forEach((link) => {
            link.classList.toggle('active', link.dataset.nav === route.name);
        });
        window.scrollTo({ top: 0, behavior: 'smooth' });
        switch (route.name) {
            case 'products': return renderProducts();
            case 'product': return renderProduct(route.param);
            case 'cart': return renderCart();
            case 'orders': return renderOrders();
            case 'center': return renderCenter();
            case 'seckill': return renderSeckill();
            case 'admin': return renderAdmin();
            default: return renderHome();
        }
    }

    window.addEventListener('hashchange', render);

    function bindCartDelegate() {
        view.addEventListener('click', (event) => {
            const addBtn = event.target.closest('[data-add-cart]');
            if (addBtn && !addBtn.disabled) {
                event.preventDefault();
                addToCart(addBtn.dataset.addCart, 1, false);
                return;
            }
            const buyBtn = event.target.closest('[data-buy]');
            if (buyBtn && !buyBtn.disabled) {
                event.preventDefault();
                buyNow(buyBtn.dataset.buy);
            }
        });
    }

    async function init() {
        bindAuth();
        bindCartDelegate();
        await loadUser();
        await refreshCartCount();
        render();
    }

    init();
})();
