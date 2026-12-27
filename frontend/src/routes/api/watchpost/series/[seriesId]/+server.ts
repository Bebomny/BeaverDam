import { error, isHttpError, json, type RequestHandler } from '@sveltejs/kit';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const PATCH: RequestHandler = async ({ request, locals, fetch, params }) => {
	if (!locals.isAdmin || !locals.userEmail) {
		throw error(403, 'Unauthorized');
	}

	const seriesId = params.seriesId;

	try {
		const body = await request.json();

		const response = await backendFetch(`/api/watchpost/series/${seriesId}`, {
			method: 'PATCH',
			userEmail: locals.userEmail,
			body,
			fetch
		});

		if (!response.ok) {
			await throwBackendError(response, 'Backend update failed');
		}

		return json({ success: true });
	} catch (err) {
		if (isHttpError(err)) {
			throw err;
		}
		console.error('BFF patch error:', err);
		throw error(500, 'Internal Server Error');
	}
};
