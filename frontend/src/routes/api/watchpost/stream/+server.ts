import { error, isHttpError, type RequestHandler } from '@sveltejs/kit';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const GET: RequestHandler = async ({ fetch, locals, request }) => {
	if (!locals.isAdmin || !locals.userEmail) {
		throw error(403, 'Forbidden');
	}

	try {
		const response = await backendFetch('/api/watchpost/stream', {
			method: 'GET',
			userEmail: locals.userEmail,
			headers: {
				Accept: 'text/event-stream'
			},
			signal: request.signal,
			fetch
		});

		if (!response.ok) {
			await throwBackendError(response, 'Backend stream failed.');
		}

		return new Response(response.body, {
			headers: {
				'Content-Type': 'text/event-stream',
				'Cache-Control': 'no-cache',
				Connection: 'keep-alive'
			}
		});
	} catch (err: unknown) {
		if (isHttpError(err)) {
			throw err;
		}
		if (err instanceof Error && err.name === 'AbortError') {
			console.log('Client disconnected, closing backend stream.');
			return new Response(null, { status: 204 });
		}

		console.error('Error connecting to sse stream: ', err);
		throw error(500, 'Could not establish event stream');
	}
};
