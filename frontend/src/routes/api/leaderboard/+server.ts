import { error, isHttpError, json, type RequestHandler } from '@sveltejs/kit';
import type { DiscordGuildVoiceChatDataResult } from '$lib/types';
import { backendFetch, throwBackendError } from '$lib/server/backend';

export const GET: RequestHandler = async ({ url, fetch }) => {
	const guildId = url.searchParams.get('guildId');
	const sort = url.searchParams.get('sort') || 'total';
	const limit = url.searchParams.get('limit') || '50';

	if (!guildId) {
		throw error(400, 'guildId is required');
	}

	try {
		const response = await backendFetch(
			`/api/analytics/voicedata/${guildId}?sort=${encodeURIComponent(sort)}&limit=${encodeURIComponent(limit)}`,
			{ fetch }
		);

		if (!response.ok) {
			await throwBackendError(response, 'Backend failed to return voicechatdata data');
		}

		const data: DiscordGuildVoiceChatDataResult = await response.json();

		return json(data);
	} catch (err) {
		if (isHttpError(err)) {
			throw err;
		}
		console.error('BFF fetch error', err);
		throw error(500, 'Internal Server Error connecting to backend');
	}
};
