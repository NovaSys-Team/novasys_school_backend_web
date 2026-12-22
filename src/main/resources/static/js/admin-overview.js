document.addEventListener('DOMContentLoaded', () => {
    const readout = document.querySelector('#chart-readout');

    if (!readout) {
        return;
    }

    const prompt = readout.textContent;
    const reset = () => { readout.textContent = prompt; };

    document.querySelectorAll('.chart-bar').forEach((bar) => {
        const show = () => { readout.textContent = bar.getAttribute('aria-label'); };
        bar.addEventListener('mouseenter', show);
        bar.addEventListener('focus', show);
        bar.addEventListener('click', show);
        bar.addEventListener('mouseleave', reset);
        bar.addEventListener('blur', reset);
    });
});
