import { dev } from '$app/environment';
import { env } from '$env/dynamic/private';
import { error } from '@sveltejs/kit';
import { createBffAuthHeaders } from './hmac';

export interface BackendFetchOptions {
	method?: string;
	body?: unknown;
	userEmail?: string | null;
	headers?: Record<string, string>;
	signal?: AbortSignal;
	fetch?: typeof globalThis.fetch;
}

function resolveBackendBaseUrl(): string {
	const configured = env.BACKEND_URL?.trim().replace(/\/+$/, '');
	if (configured) {
		return configured;
	}
	return dev ? 'http://localhost:8080' : 'http://beaverdam:8080';
}

export async function backendFetch(
	path: string,
	options: BackendFetchOptions = {}
): Promise<Response> {
	const method = (options.method ?? 'GET').toUpperCase();
	const baseUrl = resolveBackendBaseUrl();
	const normalizedPath = path.startsWith('/') ? path : `/${path}`;
	const targetUrl = new URL(normalizedPath, `${baseUrl}/`);
	const pathAndQuery = `${targetUrl.pathname}${targetUrl.search}`;

	const headers: Record<string, string> = {
		...options.headers
	};

	if (options.userEmail) {
		const bffSecret = env.BFF_INTERNAL_SECRET?.trim();
		if (!bffSecret) {
			throw new Error('BFF_INTERNAL_SECRET is not configured');
		}
		Object.assign(headers, createBffAuthHeaders(bffSecret, method, pathAndQuery, options.userEmail));
	}

	let serializedBody: string | undefined;
	if (options.body !== undefined) {
		serializedBody = JSON.stringify(options.body);
		if (!headers['Content-Type'] && !headers['content-type']) {
			headers['Content-Type'] = 'application/json';
		}
	}

	const fetchFn = options.fetch ?? globalThis.fetch;
	return fetchFn(targetUrl.toString(), {
		method,
		headers,
		body: serializedBody,
		signal: options.signal
	});
}

export async function throwBackendError(
	response: Response,
	fallbackMessage: string
): Promise<never> {
	let message = fallbackMessage;
	try {
		const contentType = response.headers.get('content-type') ?? '';
		if (contentType.includes('application/problem+json') || contentType.includes('application/json')) {
			const problem = await response.json();
			if (typeof problem?.detail === 'string' && problem.detail.trim().length > 0) {
				message = problem.detail;
			} else if (typeof problem?.title === 'string' && problem.title.trim().length > 0) {
				message = problem.title;
			}
		}
	} catch {
		// Fall back to default message if body is not valid JSON
	}

	throw error(response.status, message);
}
