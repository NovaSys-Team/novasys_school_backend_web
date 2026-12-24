document.addEventListener('DOMContentLoaded', () => {
    const tabs = document.querySelectorAll('.payment-tabs button');
    const filters = document.querySelector('#payment-filters');
    const { month, status, query } = filters.elements;

    const show = (panel) => {
        tabs.forEach((tab) => {
            const id = tab.getAttribute('aria-controls');
            tab.setAttribute('aria-pressed', String(id === panel));
            document.getElementById(id).hidden = id !== panel;
        });
        status.hidden = query.hidden = panel === 'settlements';
        filters.action = filters.action.split('#')[0] + (status.hidden ? '#settlements' : '');
    };

    tabs.forEach((tab) => tab.addEventListener('click', () => show(tab.getAttribute('aria-controls'))));
    show(location.hash === '#settlements' ? 'settlements' : 'invoices');
    month.addEventListener('change', () => filters.requestSubmit());
    status.addEventListener('change', () => filters.requestSubmit());
});
