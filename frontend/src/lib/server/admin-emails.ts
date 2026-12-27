export function parseAdminEmails(rawEmails: string | undefined | null): ReadonlySet<string> {
	if (!rawEmails) {
		return new Set();
	}

	const normalized = rawEmails
		.split(',')
		.map((entry) => entry.trim().toLowerCase())
		.filter((entry) => entry.length > 0);

	return new Set(normalized);
}

export function isAdminEmail(
	email: string | undefined | null,
	adminEmails: ReadonlySet<string>
): boolean {
	if (!email) {
		return false;
	}

	const normalized = email.trim().toLowerCase();
	return normalized.length > 0 && adminEmails.has(normalized);
}

export function normalizeCloudflareTeamDomain(teamDomain: string | undefined | null): string | null {
	if (!teamDomain) {
		return null;
	}

	const trimmed = teamDomain.trim().replace(/\/+$/, '');
	if (!trimmed) {
		return null;
	}

	if (trimmed.startsWith('https://') || trimmed.startsWith('http://')) {
		return trimmed;
	}

	return `https://${trimmed}`;
}
