import { createHmac } from 'node:crypto';

export const HEADER_USER_EMAIL = 'X-User-Email';
export const HEADER_BFF_TIMESTAMP = 'X-BFF-Timestamp';
export const HEADER_BFF_SIGNATURE = 'X-BFF-Signature';

export function buildCanonicalPayload(
	method: string,
	pathAndQuery: string,
	timestampSeconds: number | string,
	userEmail: string
): string {
	const normalizedMethod = method.trim().toUpperCase();
	const normalizedEmail = userEmail.trim().toLowerCase();
	return `${normalizedMethod}\n${pathAndQuery}\n${timestampSeconds}\n${normalizedEmail}`;
}

export function computeBffSignature(
	secret: string,
	method: string,
	pathAndQuery: string,
	timestampSeconds: number | string,
	userEmail: string
): string {
	const payload = buildCanonicalPayload(method, pathAndQuery, timestampSeconds, userEmail);
	return createHmac('sha256', secret).update(payload, 'utf8').digest('hex');
}

export function createBffAuthHeaders(
	secret: string,
	method: string,
	pathAndQuery: string,
	userEmail: string,
	timestampSeconds: number = Math.floor(Date.now() / 1000)
): Record<string, string> {
	const normalizedEmail = userEmail.trim().toLowerCase();
	const signature = computeBffSignature(
		secret,
		method,
		pathAndQuery,
		timestampSeconds,
		normalizedEmail
	);

	return {
		[HEADER_USER_EMAIL]: normalizedEmail,
		[HEADER_BFF_TIMESTAMP]: String(timestampSeconds),
		[HEADER_BFF_SIGNATURE]: signature
	};
}
