"use strict";

(function () {
    const panel = document.querySelector('#userPanel');
    if (!panel) return;

    const feedback = document.querySelector('#userFeedback');
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content || '';
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content || 'X-CSRF-TOKEN';

    function showFeedback(message, failed) {
        const box = document.createElement('div');
        box.className = `flash ${failed ? 'flash-error' : 'flash-success'}`;
        box.setAttribute('role', failed ? 'alert' : 'status');
        box.textContent = message;
        feedback.replaceChildren(box);
    }

    async function setEnabled(userId, enabled) {
        const response = await fetch(`/api/admin/users/${encodeURIComponent(userId)}/enabled`, {
            method: 'PATCH',
            headers: { 'Content-Type': 'application/json', 'Accept': 'application/json', [csrfHeader]: csrfToken },
            body: JSON.stringify({ enabled })
        });
        if (response.redirected && response.url.includes('/login')) {
            throw new Error('Your session has expired. Sign in again to manage users.');
        }
        const payload = await response.json();
        if (!response.ok) {
            throw new Error(payload.detail || `The server returned HTTP ${response.status}.`);
        }
        return payload;
    }

    const button = document.querySelector('#userToggle');
    const status = document.querySelector('#userStatus');
    button.addEventListener('click', async () => {
        const desired = panel.dataset.enabled !== 'true';
        button.disabled = true;
        feedback.replaceChildren();
        try {
            const updated = await setEnabled(panel.dataset.userId, desired);
            panel.dataset.enabled = String(updated.enabled);
            status.textContent = updated.enabled ? 'Enabled' : 'Disabled';
            status.className = `badge ${updated.enabled ? 'badge-ok' : 'badge-warn'}`;
            button.textContent = updated.enabled ? 'Disable user' : 'Enable user';
            button.className = `btn ${updated.enabled ? 'btn-danger' : 'btn-primary'}`;
            showFeedback('Account status updated.', false);
        } catch (error) {
            showFeedback(error.message || 'Could not update the account. Please try again.', true);
        } finally {
            button.disabled = false;
        }
    });
})();
