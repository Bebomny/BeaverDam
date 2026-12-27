import type { Handle } from '@sveltejs/kit';
import { dev } from '$app/environment';
import {
	checkIsAdminEmail,
	getConfiguredAdminEmails,
	verifyCloudflareAccessJwt
} from '$lib/server/auth';

export const handle: Handle = async ({ event, resolve }) => {
	if (dev) {
		const [defaultAdminEmail] = getConfiguredAdminEmails();
		event.locals.userEmail = defaultAdminEmail ?? null;
		event.locals.isAdmin = defaultAdminEmail !== undefined;
		return resolve(event);
	}

	const verifiedEmail = await verifyCloudflareAccessJwt(event.request);
	event.locals.userEmail = verifiedEmail;
	event.locals.isAdmin = checkIsAdminEmail(verifiedEmail);

	return resolve(event);
};
