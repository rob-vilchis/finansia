const whole = new Intl.NumberFormat("es-MX", {
  style: "currency",
  currency: "MXN",
  maximumFractionDigits: 0,
});

const cents = new Intl.NumberFormat("es-MX", {
  style: "currency",
  currency: "MXN",
});

/** "$1,251", or "$1,250.50" with cents. Negatives take a real minus sign. */
export function formatMXN(amount: number, withCents = false) {
  const digits = (withCents ? cents : whole).format(Math.abs(amount));
  return amount < 0 ? `−${digits}` : digits;
}

/** "+$500.00" for income, "−$86.00" for an expense, "$2,000.00" for a transfer. */
export function formatMovement(amount: number | string, type: string) {
  const value = Number(amount);
  const digits = formatMXN(Math.abs(value), true);
  if (type === "income") return `+${digits}`;
  if (type === "expense") return value < 0 ? `+${digits}` : `−${digits}`;
  return formatMXN(value, true);
}

/** "julio" becomes "Julio". */
export function capitalize(text: string) {
  return text.charAt(0).toUpperCase() + text.slice(1);
}
