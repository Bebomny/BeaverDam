import { env } from '$env/dynamic/private';
import { createRemoteJWKSet, jwtVerify } from 'jose';
import {
	isAdminEmail,
	normalizeCloudflareTeamDomain,
	parseAdminEmails
} from './admin-emails';

let cachedJwksUrl: string | null = null;
let cachedJwks: ReturnType<typeof createRemoteJWKSet> | null = null;

function getJwks(teamDomainOrigin: string): ReturnType<typeof createRemoteJWKSet> {
	const jwksUrl = `${teamDomainOrigin}/cdn-cgi/access/certs`;
	if (cachedJwks && cachedJwksUrl === jwksUrl) {
		return cachedJwks;
	}

	cachedJwksUrl = jwksUrl;
	cachedJwks = createRemoteJWKSet(new URL(jwksUrl));
	return cachedJwks;
}

export function getConfiguredAdminEmails(): ReadonlySet<string> {
	return parseAdminEmails(env.WEB_ADMIN_EMAIL);
}

export function checkIsAdminEmail(email: string | undefined | null): boolean {
	return isAdminEmail(email, getConfiguredAdminEmails());
}

export async function verifyCloudflareAccessJwt(request: Request): Promise<string | null> {
	const jwt = request.headers.get('cf-access-jwt-assertion')?.trim();
	if (!jwt) {
		return null;
	}

	const issuer = normalizeCloudflareTeamDomain(env.CF_ACCESS_TEAM_DOMAIN);
	const audience = env.CF_ACCESS_AUD?.trim();

	if (!issuer || !audience) {
		console.error(
			'Cloudflare Access JWT verification misconfigured: CF_ACCESS_TEAM_DOMAIN and CF_ACCESS_AUD must be set in production.'
		);
		return null;
	}

	try {
		const jwks = getJwks(issuer);
		const { payload } = await jwtVerify(jwt, jwks, {
			issuer,
			audience
		});

		const email = typeof payload.email === 'string' ? payload.email.trim().toLowerCase() : null;
		return email && email.length > 0 ? email : null;
	} catch (err) {
		console.warn('Rejected invalid Cloudflare Access JWT:', err instanceof Error ? err.message : err);
		return null;
	}
}
