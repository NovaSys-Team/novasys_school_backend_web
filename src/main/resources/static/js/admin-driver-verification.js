document.addEventListener('DOMContentLoaded', () => {
    const cards = document.querySelectorAll('.application-card');
    const detailFor = (card) => document.getElementById(card.getAttribute('aria-controls'));

    const markVerified = (pill, pendingTone) => {
        pill.textContent = 'VERIFIED';
        pill.classList.remove(pendingTone);
        pill.classList.add('tone--teal');
    };

    cards.forEach((card) => {
        const detail = detailFor(card);

        card.addEventListener('click', () => {
            cards.forEach((other) => {
                other.setAttribute('aria-current', String(other === card));
                detailFor(other).hidden = other !== card;
            });
        });

        // Sample behavior: the approval lasts until the page is reloaded.
        detail.querySelector('.review-button--approve').addEventListener('click', () => {
            markVerified(card.querySelector('.application-pill'), 'tone--danger');
            markVerified(detail.querySelector('.review-status'), 'tone--warning');
        });
    });
});
