import { HttpException, HttpStatus } from '@nestjs/common';

export interface ApiErrorDetail {
  field?: string;
  message: string;
}

export class ApiError extends HttpException {
  readonly code: string;
  readonly details?: unknown;

  constructor(code: string, status: HttpStatus, message: string, details?: unknown) {
    super({ error: { code, message, ...(details !== undefined ? { details } : {}) } }, status);
    this.code = code;
    this.details = details;
  }
}

export const Errors = {
  validation: (message: string, details?: unknown) =>
    new ApiError('VALIDATION_ERROR', HttpStatus.BAD_REQUEST, message, details),
  unauthorized: (message = 'Authentication required') =>
    new ApiError('UNAUTHORIZED', HttpStatus.UNAUTHORIZED, message),
  forbidden: (message = 'Operation is not allowed') =>
    new ApiError('FORBIDDEN', HttpStatus.FORBIDDEN, message),
  notFound: (message = 'Resource not found') =>
    new ApiError('NOT_FOUND', HttpStatus.NOT_FOUND, message),
  conflict: (message: string, code = 'CONFLICT', details?: unknown) =>
    new ApiError(code, HttpStatus.CONFLICT, message, details),
  unprocessable: (code: string, message: string, details?: unknown) =>
    new ApiError(code, HttpStatus.UNPROCESSABLE_ENTITY, message, details),
};
