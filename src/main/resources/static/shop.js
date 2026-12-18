const select = id => document.getElementById(id);
const price = value => "₹" + value.toLocaleString("en-IN");
let cart = {};
let catalog = [];
let busy = false;

async function request(url, options) {
    const response = await fetch(url, options);
    if (!response.ok) throw new Error("HTTP " + response.status);
    return response.json();
}

async function change(id, delta) {
    if (busy) return;
    busy = true;
    const next = {...cart, [id]: (cart[id] || 0) + delta};
    if (next[id] === 0) delete next[id];
    select("message").textContent = "";
    try {
        const quote = await request("/api/cart/quote", {
            method: "POST",
            headers: {"Content-Type": "application/json"},
            body: JSON.stringify(next)
        });
        cart = next;
        select("count").textContent = quote.quantity + (quote.quantity === 1 ? " item" : " items");
        select("total").textContent = price(quote.totalInr);
        render();
    } catch {
        select("message").textContent = "Cart unchanged. Check the server and try again.";
    } finally {
        busy = false;
    }
}

function render() {
    select("products").replaceChildren();
    for (const product of catalog) {
        const row = document.createElement("article");
        row.innerHTML = '<div><strong></strong><span></span></div><section><button>−</button><b></b><button>+</button></section>';
        row.querySelector("strong").textContent = product.name;
        row.querySelector("span").textContent = price(product.priceInr);
        const quantity = cart[product.id] || 0;
        row.querySelector("b").textContent = quantity;
        const [minus, plus] = row.querySelectorAll("button");
        minus.disabled = quantity === 0;
        plus.disabled = quantity >= 99;
        minus.ariaLabel = "Remove one " + product.name;
        plus.ariaLabel = "Add one " + product.name;
        minus.onclick = () => change(product.id, -1);
        plus.onclick = () => change(product.id, 1);
        select("products").append(row);
    }
}

request("/api/products").then(products => {
    catalog = products;
    render();
}).catch(() => {
    select("products").textContent = "Could not load products. Refresh to retry.";
});
