import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import axios from 'axios';
import App from './App';

jest.mock('axios', () => ({ post: jest.fn(), get: jest.fn() }));

beforeAll(() => {
  // jsdom does not implement object URLs
  global.URL.createObjectURL = () => 'blob:preview';
  global.URL.revokeObjectURL = () => {};
});

afterEach(() => jest.clearAllMocks());

const selectImage = () => {
  const file = new File(['img'], 'form.png', { type: 'image/png' });
  fireEvent.change(screen.getByLabelText(/upload image/i), { target: { files: [file] } });
};

test('renders the uploader with Extract disabled until an image is chosen', () => {
  render(<App />);
  expect(screen.getByRole('heading', { name: /form data extractor/i })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: /extract/i })).toBeDisabled();

  selectImage();

  expect(screen.getByRole('button', { name: /extract/i })).toBeEnabled();
  expect(screen.getByAltText(/preview/i)).toHaveAttribute('src', 'blob:preview');
});

test('Cancel clears the selected image', () => {
  render(<App />);
  selectImage();
  fireEvent.click(screen.getByRole('button', { name: /cancel/i }));
  expect(screen.queryByAltText(/preview/i)).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: /extract/i })).toBeDisabled();
});

test('uploads the image, runs extraction and shows the extracted fields', async () => {
  const result = {
    file_id: 'f1',
    run_id: 'run-123',
    document_type: 'health_form',
    pages: [{ page: 1, fields: [{ name: 'patient_name', value: 'Asha Rao', confidence: 0.91 }], tables: [] }],
    warnings: [],
    processing_time_ms: 1200,
  };
  axios.post.mockImplementation((url) =>
    url.endsWith('/v1/uploads')
      ? Promise.resolve({ data: { fileId: 'f1', runId: 'run-123' } })
      : Promise.resolve({ data: result })
  );
  axios.get.mockResolvedValue({ data: { status: 'COMPLETED', result } });

  render(<App />);
  selectImage();
  fireEvent.click(screen.getByRole('button', { name: /extract/i }));

  await waitFor(
    () => expect(screen.getByText(/data extraction completed successfully/i)).toBeInTheDocument(),
    { timeout: 12000 }
  );

  expect(axios.post).toHaveBeenCalledWith(
    'http://localhost:8080/v1/uploads', expect.any(FormData), expect.anything()
  );
  expect(axios.get).toHaveBeenCalledWith('http://localhost:8080/v1/runs/run-123');
  expect(screen.getAllByText(/Asha Rao/).length).toBeGreaterThan(0);
}, 15000);
