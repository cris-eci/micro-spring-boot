/* app.js – Front-end helpers for MicroSpringBoot demo page */

async function sendGreeting() {
    const name = document.getElementById('nameInput').value.trim();
    const url = name
        ? '/App/greeting?name=' + encodeURIComponent(name)
        : '/App/greeting';

    try {
        const response = await fetch(url);
        const text = await response.text();
        document.getElementById('result').textContent = text;
    } catch (err) {
        document.getElementById('result').textContent = 'Error: ' + err.message;
    }
}
