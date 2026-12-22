document.addEventListener('DOMContentLoaded', () => {
    const rows = [...document.querySelectorAll('.student-row')];
    const search = document.querySelector('#student-search');
    const school = document.querySelector('#school-filter');
    const showButtons = document.querySelectorAll('.segmented button');
    const empty = document.querySelector('.students-empty');
    let show = 'all';

    const nameIn = (row) => row.querySelector('.student-name');
    const detailFor = (row) => document.getElementById(nameIn(row).getAttribute('aria-controls'));
    const isSelected = (row) => nameIn(row).getAttribute('aria-current') === 'true';

    const select = (selected) => {
        rows.forEach((row) => {
            nameIn(row).setAttribute('aria-current', String(row === selected));
            detailFor(row).hidden = row !== selected;
        });
    };

    const matches = (row) => row.dataset.search.toLowerCase().includes(search.value.trim().toLowerCase())
        && (!school.value || row.dataset.school === school.value)
        && (show !== 'fees-due' || row.dataset.feesDue === 'true')
        && (show !== 'no-vehicle' || row.dataset.assigned === 'false');

    const applyFilters = () => {
        rows.forEach((row) => { row.hidden = !matches(row); });
        const visible = rows.filter((row) => !row.hidden);
        empty.textContent = visible.length ? '' : 'No students match these filters.';
        // The detail panel always belongs to a student that is still in the list.
        if (!visible.some(isSelected)) {
            select(visible[0]);
        }
    };

    rows.forEach((row) => {
        nameIn(row).addEventListener('click', () => {
            select(row);
            // On small screens the panel sits below the list.
            detailFor(row).scrollIntoView({ block: 'nearest' });
        });
    });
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
