document.addEventListener('DOMContentLoaded', () => {
    const rows = [...document.querySelectorAll('.student-row')];
    const search = document.querySelector('#student-search');
    const school = document.querySelector('#school-filter');
    const showButtons = document.querySelectorAll('.segmented button');
    const empty = document.querySelector('.students-empty');
    let show = 'all';

    const matches = (row) => row.dataset.search.toLowerCase().includes(search.value.trim().toLowerCase())
        && (!school.value || row.dataset.school === school.value)
        && (show !== 'fees-due' || row.dataset.feesDue === 'true')
        && (show !== 'no-vehicle' || row.dataset.assigned === 'false');

    const applyFilters = () => {
        rows.forEach((row) => { row.hidden = !matches(row); });
        empty.textContent = rows.every((row) => row.hidden) ? 'No students match these filters.' : '';
    };

    search.addEventListener('input', applyFilters);
    school.addEventListener('change', applyFilters);
    showButtons.forEach((button) => {
        button.addEventListener('click', () => {
            show = button.dataset.show;
            showButtons.forEach((other) => other.setAttribute('aria-pressed', String(other === button)));
            applyFilters();
        });
    });
});
