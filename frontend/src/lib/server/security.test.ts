import assert from 'node:assert/strict';
import test from 'node:test';
import {
	isAdminEmail,
	normalizeCloudflareTeamDomain,
	parseAdminEmails
} from './admin-emails.ts';
import {
	computeBffSignature,
	createBffAuthHeaders,
	HEADER_BFF_SIGNATURE,
	HEADER_BFF_TIMESTAMP,
	HEADER_USER_EMAIL
} from './hmac.ts';

test('parseAdminEmails and isAdminEmail enforce exact case-insensitive set membership', () => {
	const admins = parseAdminEmails('Admin@Example.com, Second.Admin@Test.org , ');

	assert.equal(isAdminEmail('admin@example.com', admins), true);
	assert.equal(isAdminEmail('  ADMIN@EXAMPLE.COM ', admins), true);
	assert.equal(isAdminEmail('second.admin@test.org', admins), true);

	// Substring attacks that previously passed ADMIN_EMAIL.includes(cfEmail)
	assert.equal(isAdminEmail('', admins), false);
	assert.equal(isAdminEmail('@', admins), false);
	assert.equal(isAdminEmail('example.com', admins), false);
	assert.equal(isAdminEmail('admin', admins), false);
	assert.equal(isAdminEmail('evil-admin@example.com', admins), false);
	assert.equal(isAdminEmail(null, admins), false);
});

test('normalizeCloudflareTeamDomain normalizes origin without trailing slash', () => {
	assert.equal(
		normalizeCloudflareTeamDomain('myteam.cloudflareaccess.com/'),
		'https://myteam.cloudflareaccess.com'
	);
	assert.equal(
		normalizeCloudflareTeamDomain(' https://myteam.cloudflareaccess.com/// '),
		'https://myteam.cloudflareaccess.com'
	);
	assert.equal(normalizeCloudflareTeamDomain('   '), null);
});

test('computeBffSignature produces deterministic lowercase HMAC-SHA256 hex matching Java verifier', () => {
	const secret = '0123456789abcdef0123456789abcdef';
	const sig1 = computeBffSignature(
		secret,
		'get',
		'/api/watchpost/stats?foo=bar',
		1700000000,
		'  Admin@Example.com '
	);
	const sig2 = computeBffSignature(
		secret,
		'GET',
		'/api/watchpost/stats?foo=bar',
		'1700000000',
		'admin@example.com'
	);

	assert.equal(sig1, '2172df57b79af4b653d45661108ce20bb8acd5cfb3d4be18b6eabfc2a29b310a');
	assert.equal(sig1, sig2);

	const headers = createBffAuthHeaders(
		secret,
		'GET',
		'/api/watchpost/stats?foo=bar',
		'Admin@Example.com',
		1700000000
	);
	assert.equal(headers[HEADER_USER_EMAIL], 'admin@example.com');
	assert.equal(headers[HEADER_BFF_TIMESTAMP], '1700000000');
	assert.equal(headers[HEADER_BFF_SIGNATURE], sig1);
});
