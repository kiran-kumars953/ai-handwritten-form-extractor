import axios from 'axios';
import React, { useState, useRef } from 'react';

// Backend base URL. Override with REACT_APP_API_URL in frontend/.env (see .env.example).
const API_BASE = process.env.REACT_APP_API_URL || 'http://localhost:8080';

const Home = () => {
  // State management
  const [image, setImage] = useState(null);
  const [previewUrl, setPreviewUrl] = useState('');
  const [messages, setMessages] = useState([]);
  const [progress, setProgress] = useState(0);
  const [isProcessing, setIsProcessing] = useState(false);
  const [extractionData, setExtractionData] = useState(null);
  const [viewMode, setViewMode] = useState('json'); // 'json' or 'table'
  const [history, setHistory] = useState([]);
  const [runId, setRunId] = useState(null);
  const fileInputRef = useRef(null);

  // Add message to the message list, with optional delay
  const addMessage = async (text, delayMs = 400) => {
    if (delayMs > 0) await new Promise(res => setTimeout(res, delayMs));
    setMessages(prev => [...prev, { id: Date.now() + Math.random(), text, timestamp: new Date().toLocaleTimeString() }]);
  };

  // API calls
  const uploadImage = async (file) => {
    const formData = new FormData();
    formData.append('file', file);

    const response = await axios.post(`${API_BASE}/v1/uploads`, formData, {
      headers: {
        'Content-Type': 'multipart/form-data'
      }
    });
    return response.data.runId;
  };

  const startExtraction = async (runId) => {
    const response = await axios.get(`${API_BASE}/v1/runs/${runId}`);
    return response.data;
  };

  const getExtractionResult = async (runId, format = 'json') => {
    const response = await axios.post(
      `${API_BASE}/v1/exports`,
      { runId, format },
      {
        headers: { 'Content-Type': 'application/json' },
        responseType: format === 'csv' ? 'text' : 'json',
      }
    );
    return response.data;
  };

  const handleExtract = async () => {
    if (!image) return;

    setIsProcessing(true);
    setProgress(0);
    setMessages([]);
    setExtractionData(null);

    try {
      await addMessage('Image upload started...');
      setProgress(10);

      const newRunId = await uploadImage(image);

      setRunId(newRunId);

      await addMessage('Image upload completed.');
      setProgress(20);

      await addMessage(`Run ID generated: ${newRunId}`);
      setProgress(30);

      await addMessage('Data extraction started...');
      setProgress(40);

      await startExtraction(newRunId);

      await addMessage('Data processing started...');
      setProgress(60);

      // Poll for completion
      let result = null;
      let tries = 0;
      while (true) {
        await new Promise(resolve => setTimeout(resolve, 1400)); // Slower polling
        try {
          result = await getExtractionResult(newRunId, 'json');
          break;
        } catch (error) {
          tries += 1;
          if (tries > 15) throw new Error('Timeout waiting for extraction result.');
        }
      }

      await addMessage('Generating response...');
      setProgress(80);

      await new Promise(res => setTimeout(res, 1200));

      setExtractionData(result);

      await addMessage('Data extraction completed successfully!'); // This is your final message!
      setProgress(100);

      setHistory(prev => [{
        id: newRunId,
        timestamp: new Date().toLocaleString(),
        status: 'completed'
      }, ...prev]);
    } catch (error) {
      await addMessage(`Error: ${error.message}`);
    } finally {
      setIsProcessing(false);
    }
  };

  const handleImageUpload = (e) => {
    const file = e.target.files[0];
    if (file) {
      setImage(file);
      const url = URL.createObjectURL(file);
      setPreviewUrl(url);
    }
  };

  const handleCancel = () => {
    setImage(null);
    setPreviewUrl('');
    setMessages([]);
    setProgress(0);
    setExtractionData(null);
    setRunId(null);
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  const downloadData = async (format) => {
    if (!runId) return;

    try {
      const result = await getExtractionResult(runId, format);

      if (format === 'csv') {
        const blob = new Blob([result], { type: 'text/csv' });
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `extraction.${format}`;
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        URL.revokeObjectURL(url);
      } else {
        const dataStr = JSON.stringify(result, null, 2);
        const dataBlob = new Blob([dataStr], { type: 'application/json' });
        const url = URL.createObjectURL(dataBlob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `extraction.${format}`;
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        URL.revokeObjectURL(url);
      }
    } catch (error) {
      await addMessage(`Download error: ${error.message}`);
    }
  };

  // Handles both raw array-of-fields and ExtractionResult style structures
  const extractFlatFields = (data) => {
    if (!data) return [];
    // Direct array [{name, value, ...}]
    if (Array.isArray(data) && data.length && data[0].name && data[0].value) {
      return data;
    }
    // ExtractionResult.pages[0].fields style
    if (data.pages && Array.isArray(data.pages) && data.pages.length) {
      // Flatten all pages' fields
      return data.pages.flatMap(p => p?.fields ?? []);
    }
    return [];
  };

  const renderTable = () => {
    const fields = extractFlatFields(extractionData);
    if (!fields || !fields.length) return <span>No fields found.</span>;
    // Discover dynamically which headers/fields to show
    const allKeys = Array.from(
      new Set(fields.flatMap(field => Object.keys(field)))
    );

    return (
      <table className="min-w-full bg-white border border-gray-200">
        <thead>
          <tr className="bg-gray-50">
            {allKeys.map(key => (
              <th key={key} className="px-4 py-2 border border-gray-300 text-left font-medium text-gray-700">
                {key.replace(/_/g, ' ').replace(/^\w/, w => w.toUpperCase())}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {fields.map((item, idx) => (
            <tr key={idx} className="border-t">
              {allKeys.map(key => (
                <td key={key} className="px-4 py-2 border border-gray-300 whitespace-pre">
                  {item[key] == null ? '' : typeof item[key] === 'object' ? JSON.stringify(item[key]) : String(item[key])}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    );
  };

  return (
    <div className="min-h-screen bg-gradient-to-br from-blue-50 to-indigo-100">
      {/* Sticky Header */}
      <header className="sticky top-0 z-50 bg-white shadow-lg border-b-4 border-indigo-500">
        <div className="container mx-auto px-6 py-4">
          <h1 className="text-3xl font-bold bg-gradient-to-r from-indigo-600 to-purple-600 bg-clip-text text-transparent">
            📋 Form Data Extractor
          </h1>
        </div>
      </header>

      <div className="container mx-auto px-6 py-8">
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-8">
          {/* Left Side - Upload Component */}
          <div className="bg-white rounded-xl shadow-lg p-6">
            <h2 className="text-2xl font-semibold text-gray-800 mb-6">Upload & Process</h2>
            
            {/* File Upload */}
            <div className="mb-6">
              <label htmlFor="form-image" className="block text-sm font-medium text-gray-700 mb-2">
                Upload Image
              </label>
              <input
                id="form-image"
                ref={fileInputRef}
                type="file"
                accept="image/*"
                onChange={handleImageUpload}
                className="w-full p-3 border-2 border-dashed border-gray-300 rounded-lg focus:border-indigo-500 focus:outline-none"
              />
            </div>

            {/* Image Preview */}
            {previewUrl && (
              <div className="mb-6">
                <h3 className="text-lg font-medium text-gray-700 mb-2">Preview</h3>
                <img 
                  src={previewUrl} 
                  alt="Preview" 
                  className="max-w-full h-48 object-contain border rounded-lg"
                />
              </div>
            )}

            {/* Buttons */}
            <div className="flex space-x-4">
              <button
                onClick={handleExtract}
                disabled={!image || isProcessing}
                className="flex-1 bg-indigo-600 text-white py-3 px-6 rounded-lg font-medium hover:bg-indigo-700 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
              >
                {isProcessing ? 'Processing...' : 'Extract'}
              </button>
              <button
                onClick={handleCancel}
                className="flex-1 bg-gray-500 text-white py-3 px-6 rounded-lg font-medium hover:bg-gray-600 transition-colors"
              >
                Cancel
              </button>
            </div>
          </div>

          {/* Right Side - Messages & Progress */}
          <div className="bg-white rounded-xl shadow-lg p-6">
            <h2 className="text-2xl font-semibold text-gray-800 mb-6">Processing Status</h2>
            
            {/* Messages */}
            <div className="mb-6 max-h-64 overflow-y-auto space-y-2">
              {messages.map((msg) => (
                <div key={msg.id} className="flex items-start space-x-2 p-3 bg-blue-50 rounded-lg border-l-4 border-blue-500">
                  <div className="w-2 h-2 bg-blue-500 rounded-full mt-2 flex-shrink-0"></div>
                  <div>
                    <p className="text-sm text-gray-700">{msg.text}</p>
                    <p className="text-xs text-gray-500">{msg.timestamp}</p>
                  </div>
                </div>
              ))}
            </div>

            {/* Progress Bar */}
            {isProcessing && (
              <div className="mb-6">
                <div className="flex justify-between text-sm text-gray-600 mb-2">
                  <span>Progress</span>
                  <span>{progress}%</span>
                </div>
                <div className="w-full bg-gray-200 rounded-full h-3">
                  <div 
                    className="bg-gradient-to-r from-blue-500 to-indigo-600 h-3 rounded-full transition-all duration-300 ease-out"
                    style={{ width: `${progress}%` }}
                  ></div>
                </div>
              </div>
            )}
          </div>
        </div>

        {/* Results Section */}
        {extractionData && (
          <div className="mt-8 bg-white rounded-xl shadow-lg p-6">
            <div className="flex justify-between items-center mb-6">
              <h2 className="text-2xl font-semibold text-gray-800">Extraction Results</h2>
              <div className="flex space-x-2">
                <button
                  onClick={() => setViewMode('json')}
                  className={`px-4 py-2 rounded-lg font-medium ${
                    viewMode === 'json' 
                      ? 'bg-indigo-600 text-white' 
                      : 'bg-gray-200 text-gray-700 hover:bg-gray-300'
                  }`}
                >
                  JSON View
                </button>
                <button
                  onClick={() => setViewMode('table')}
                  className={`px-4 py-2 rounded-lg font-medium ${
                    viewMode === 'table' 
                      ? 'bg-indigo-600 text-white' 
                      : 'bg-gray-200 text-gray-700 hover:bg-gray-300'
                  }`}
                >
                  Table View
                </button>
                <button
                  onClick={() => downloadData('json')}
                  className="px-4 py-2 bg-green-600 text-white rounded-lg font-medium hover:bg-green-700"
                >
                  Download JSON
                </button>
                <button
                  onClick={() => downloadData('csv')}
                  className="px-4 py-2 bg-blue-600 text-white rounded-lg font-medium hover:bg-blue-700"
                >
                  Download CSV
                </button>
              </div>
            </div>

            <div className="border rounded-lg p-4 max-h-96 overflow-y-auto">
              {viewMode === 'json' ? (
                <pre className="text-sm text-gray-800 text-left" style={{textAlign: 'left'}}>
                  {JSON.stringify(extractionData, null, 2)}
                </pre>
              ) : (
                <div className="overflow-x-auto">
                  {renderTable()}
                </div>
              )}
            </div>
          </div>
        )}

        {/* History Section */}
        {history.length > 0 && (
          <div className="mt-8 bg-white rounded-xl shadow-lg p-6">
            <h2 className="text-2xl font-semibold text-gray-800 mb-6">Extraction History</h2>
            <div className="overflow-x-auto">
              <table className="min-w-full bg-white border border-gray-200">
                <thead>
                  <tr className="bg-gray-50">
                    <th className="px-4 py-2 border border-gray-300 text-left font-medium text-gray-700">Run ID</th>
                    <th className="px-4 py-2 border border-gray-300 text-left font-medium text-gray-700">Timestamp</th>
                    <th className="px-4 py-2 border border-gray-300 text-left font-medium text-gray-700">Status</th>
                  </tr>
                </thead>
                <tbody>
                  {history.map((item) => (
                    <tr key={item.id} className="border-t">
                      <td className="px-4 py-2 border border-gray-300">{item.id}</td>
                      <td className="px-4 py-2 border border-gray-300">{item.timestamp}</td>
                      <td className="px-4 py-2 border border-gray-300">
                        <span className={`px-2 py-1 rounded-full text-xs ${
                          item.status === 'completed' 
                            ? 'bg-green-100 text-green-800' 
                            : 'bg-yellow-100 text-yellow-800'
                        }`}>
                          {item.status}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};

export default Home;