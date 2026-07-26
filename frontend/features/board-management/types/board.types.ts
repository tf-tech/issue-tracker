export interface Board {
  id: string;
  name: string;
  description?: string;
  createdAt: string;
}

export interface CreateBoardRequest {
  name: string;
  description?: string;
}

/**
 * Board update payload.
 *
 * `name` is required: the backend maps this to a full replacement (`PUT`) and
 * rejects a missing or blank name.
 */
export interface UpdateBoardRequest {
  name: string;
  description?: string;
}
