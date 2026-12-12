document.addEventListener('DOMContentLoaded', () => {
    const sidebar = document.querySelector('.admin-sidebar');
    const toggle = document.querySelector('.sidebar-toggle');

    if (sidebar && toggle) {
        toggle.addEventListener('click', () => {
            const collapsed = sidebar.classList.toggle('is-collapsed');
            toggle.setAttribute('aria-expanded', String(!collapsed));
        });
    }

    document.querySelectorAll('.nav-item--future').forEach((item) => {
        item.addEventListener('click', (event) => {
            event.preventDefault();
        });
    });
});
