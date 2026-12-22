document.addEventListener('DOMContentLoaded', () => {
    const form = document.querySelector('#report-form');
    const from = document.querySelector('#report-from');
    const to = document.querySelector('#report-to');
    const generate = document.querySelector('.generate-button');

    if (!form) {
        return;
    }

    // The button names the chosen format, as in "Generate PDF".
    form.querySelectorAll('input[name="format"]').forEach((format) => {
        format.addEventListener('change', () => { generate.textContent = `Generate ${format.value}`; });
    });

    // Keep the date range in order: To can't come before From.
    from.addEventListener('change', () => { to.min = from.value; });
    to.addEventListener('change', () => { from.max = to.value; });
});
