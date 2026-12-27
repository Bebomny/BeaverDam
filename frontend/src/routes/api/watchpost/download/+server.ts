import { error, isHttpError, json, type RequestHandler } from '@sveltejs/kit';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const POST: RequestHandler = async ({ request, locals, fetch }) => {
	if (!locals.isAdmin || !locals.userEmail) {
		throw error(403, 'Forbidden');
	}

	const { animeItemId } = await request.json();

	if (!animeItemId) {
		throw error(400, 'Missing item id');
	}

	try {
		const response = await backendFetch(`/api/watchpost/download/${animeItemId}`, {
			method: 'POST',
			userEmail: locals.userEmail,
			headers: {
				'Content-Type': 'application/json'
			},
			fetch
		});

		if (!response.ok) {
			await throwBackendError(response, 'Backend failed to download anime item');
		}

		return json({ success: true });
	} catch (err) {
		if (isHttpError(err)) {
			throw err;
		}
		console.error('BFF error on download request:', err);
		throw error(500, 'Internal Server Error connecting to backend');
	}
};
