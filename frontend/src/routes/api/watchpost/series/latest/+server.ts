import { error, isHttpError, json, type RequestHandler } from '@sveltejs/kit';
import type { ShowSeriesDetailsFullResult } from '$lib/types';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const GET: RequestHandler = async ({ url, request, locals, fetch }) => {
	if (!locals.isAdmin || !locals.userEmail) {
		throw error(403, 'Forbidden');
	}

	const limit = url.searchParams.get('limit') || '50';
	const page = url.searchParams.get('page') || '0';

	const { unsubmittedOnly = false } = await request.json();

	try {
		const response = await backendFetch(
			`/api/watchpost/series/latest?unsubmitted=${unsubmittedOnly}&page=${page}&limit=${limit}`,
			{
				method: 'GET',
				userEmail: locals.userEmail,
				headers: {
					'Content-Type': 'application/json'
				},
				fetch
			}
		);

		if (!response.ok) {
			await throwBackendError(response, 'Backend failed to return showSeries data');
		}

		const data: ShowSeriesDetailsFullResult = await response.json();

		return json(data);
	} catch (err) {
		if (isHttpError(err)) {
			throw err;
		}
		console.error('BFF fetch error', err);
		throw error(500, 'Internal Server Error connecting to backend');
	}
};
