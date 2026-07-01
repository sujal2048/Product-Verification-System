function getToken() { return localStorage.getItem('token'); }
function getRole() { return localStorage.getItem('role'); }
function getUsername() { return localStorage.getItem('username'); }
function requireAuth() {
  if (!getToken()) { window.location.href = '/index.html'; }
}
function logout() {
  localStorage.clear();
  window.location.href = '/index.html';
}
async function api(path, options = {}) {
  options.headers = options.headers || {};
  const token = getToken();
  if (token) options.headers['Authorization'] = 'Bearer ' + token;
  const res = await fetch(path, options);
  if (res.status === 401) { logout(); throw new Error('Unauthorized'); }
  return res;
}
function renderTopbar(active) {
  const role = getRole();
  const links = [];
  if (role === 'ADMIN') links.push(['/pages/upload.html', 'Bulk Upload']);
  links.push(['/pages/validate.html', 'Validate']);
  if (role === 'ADMIN') links.push(['/pages/report.html', 'Reports']);
  const nav = links.map(([href, label]) =>
    `<a href="${href}" ${active===label ? 'style="color:#fff;font-weight:700"' : ''}>${label}</a>`).join('');
  document.getElementById('topbar').innerHTML =
    `<div><strong>Product Verification</strong> <small class="hint">(${getUsername()} · ${role})</small></div>
     <div>${nav}<a href="#" onclick="logout()">Logout</a></div>`;
}
